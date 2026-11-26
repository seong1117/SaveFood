package com.savefood.app.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.savefood.app.MainActivity;
import com.savefood.app.R;
import com.savefood.app.data.FoodRepository;
import com.savefood.app.model.FoodItem;
import com.savefood.app.model.Leftover;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 홈: 임박 알림 카드 + 보관 위치별 목록.
 * 식품과 남은 요리를 구분하지 않고 냉장고 / 냉동고 / 실온 세 페이지로 나눠 기한 순으로 보여준다.
 * 왼쪽으로 스와이프(또는 탭 선택)하면 다음 위치로 넘어간다.
 */
public class HomeFragment extends Fragment
        implements FoodMenuBottomSheet.Listener, LeftoverBottomSheet.Listener,
        HomeEntryAdapter.OnEntryListener {

    /** 임박 카드에 보여줄 최대 칩 개수 (넘으면 "+N개 더") */
    private static final int MAX_URGENT_CHIPS = 6;

    private final FoodRepository repo = FoodRepository.get();
    // 식품이 Firestore 에서 도착하거나 바뀔 때 목록을 다시 그린다
    private final Runnable onRepoChanged = this::refresh;

    private StoragePagerAdapter pagerAdapter;
    private TabLayout tabs;
    private ChipGroup chipsUrgent;
    private View cardUrgent;

    private FloatingActionButton fabScan;
    private View layoutBatchAction;
    private TextView tvSelectedCount;

    private boolean isSelectionMode = false;
    private final Set<String> selectedIds = new HashSet<>();
    private OnBackPressedCallback onBackPressedCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        TextView tvDate = view.findViewById(R.id.tv_date);
        tvDate.setText(new SimpleDateFormat("yyyy.MM.dd EEEE", Locale.KOREA).format(new Date()));

        chipsUrgent = view.findViewById(R.id.chips_urgent);
        cardUrgent = view.findViewById(R.id.card_urgent);
        tabs = view.findViewById(R.id.tabs);
        fabScan = view.findViewById(R.id.fab_scan);
        layoutBatchAction = view.findViewById(R.id.layout_batch_action);
        tvSelectedCount = view.findViewById(R.id.tv_selected_count);

        // 보관 위치별 페이지 (왼쪽 스와이프: 냉장고 → 냉동고 → 실온)
        ViewPager2 pager = view.findViewById(R.id.pager);
        pagerAdapter = new StoragePagerAdapter(this);
        pager.setAdapter(pagerAdapter);
        pager.setOffscreenPageLimit(StorageType.values().length);
        new TabLayoutMediator(tabs, pager,
                (tab, position) -> tab.setText(StorageType.values()[position].label)).attach();

        fabScan.setOnClickListener(v ->
                ((MainActivity) requireActivity()).switchTab(R.id.nav_scan));
        view.findViewById(R.id.btn_bell).setOnClickListener(v ->
                new NotificationHistorySheet().show(getChildFragmentManager(), "notification_history"));

        view.findViewById(R.id.btn_batch_delete).setOnClickListener(v -> deleteSelectedItems());
        view.findViewById(R.id.btn_batch_cancel).setOnClickListener(v -> exitSelectionMode());
        view.findViewById(R.id.btn_move_left).setOnClickListener(v -> moveSelectedItems(false));
        view.findViewById(R.id.btn_move_right).setOnClickListener(v -> moveSelectedItems(true));

        onBackPressedCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                exitSelectionMode();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), onBackPressedCallback);
    }

    @Override
    public void onStart() {
        super.onStart();
        repo.addOnChangeListener(onRepoChanged);
        refresh();
    }

    @Override
    public void onStop() {
        super.onStop();
        repo.removeOnChangeListener(onRepoChanged);
    }

    /** 식품 + 남은 요리를 합쳐 기한순으로 정렬한 뒤 보관 위치별로 나눠 다시 그린다. */
    private void refresh() {
        if (pagerAdapter == null || getView() == null) return;

        List<HomeEntry> all = new ArrayList<>();
        // 기한 정보가 없는 데이터는 D-day 를 계산할 수 없어 건너뛴다 (한 건 때문에 홈 전체가 죽지 않도록)
        for (FoodItem f : repo.getFoods()) if (f.expiryDate != null) all.add(HomeEntry.from(f));
        for (Leftover l : repo.getLeftovers()) if (l.safeUntil != null) all.add(HomeEntry.from(l));
        Collections.sort(all, HomeEntry.BY_EXPIRY);

        StorageType[] types = StorageType.values();
        List<List<HomeEntry>> pages = HomeEntry.groupByStorage(all);
        pagerAdapter.submit(pages);
        pagerAdapter.setSelectionState(isSelectionMode, selectedIds);

        // 탭에 개수 표시: "냉장고 5"
        for (int i = 0; i < types.length; i++) {
            TabLayout.Tab tab = tabs.getTabAt(i);
            if (tab != null) tab.setText(types[i].label + " " + pages.get(i).size());
        }

        bindUrgent(all);
    }

    /** 임박(기한 1일 이하 포함, 지난 것 포함) 항목을 상단 카드에 칩으로 보여준다. */
    private void bindUrgent(List<HomeEntry> all) {
        chipsUrgent.removeAllViews();
        int urgentCount = 0;
        for (HomeEntry e : all) {
            if (!e.urgent) continue;
            urgentCount++;
            if (urgentCount <= MAX_URGENT_CHIPS) addUrgentChip(e.name + " " + e.remainText);
        }
        if (urgentCount > MAX_URGENT_CHIPS) addUrgentChip("+" + (urgentCount - MAX_URGENT_CHIPS) + "개 더");
        cardUrgent.setVisibility(urgentCount == 0 ? View.GONE : View.VISIBLE);
    }

    private void addUrgentChip(String text) {
        Chip chip = new Chip(requireContext());
        chip.setText(text);
        chip.setClickable(false);
        chip.setCheckable(false);
        chip.setChipBackgroundColorResource(R.color.white);
        chip.setTextColor(requireContext().getColor(R.color.red));
        chipsUrgent.addView(chip);
    }

    // ----- HomeEntryAdapter.OnEntryListener -----
    @Override
    public void onClick(HomeEntry entry) {
        if (isSelectionMode) {
            toggleSelection(entry);
        } else {
            if (entry.type == HomeEntry.TYPE_LEFTOVER) {
                LeftoverBottomSheet.newInstance(entry.id).show(getChildFragmentManager(), "leftover_menu");
            } else {
                FoodMenuBottomSheet.newInstance(entry.id).show(getChildFragmentManager(), "food_menu");
            }
        }
    }

    @Override
    public void onLongClick(HomeEntry entry) {
        if (!isSelectionMode) {
            enterSelectionMode(entry);
        } else {
            toggleSelection(entry);
        }
    }

    private void enterSelectionMode(HomeEntry entry) {
        isSelectionMode = true;
        selectedIds.clear();
        selectedIds.add(entry.id);
        refreshSelectionState();
        onBackPressedCallback.setEnabled(true);
    }

    private void toggleSelection(HomeEntry entry) {
        if (selectedIds.contains(entry.id)) {
            selectedIds.remove(entry.id);
        } else {
            selectedIds.add(entry.id);
        }
        refreshSelectionState();
    }

    private void exitSelectionMode() {
        isSelectionMode = false;
        selectedIds.clear();
        refreshSelectionState();
        onBackPressedCallback.setEnabled(false);
    }

    private void refreshSelectionState() {
        tvSelectedCount.setText(selectedIds.size() + "개 선택됨");
        layoutBatchAction.setVisibility(isSelectionMode ? View.VISIBLE : View.GONE);
        fabScan.setVisibility(isSelectionMode ? View.GONE : View.VISIBLE);
        if (isSelectionMode) {
            updateMoveButtonLabels();
        }
        if (pagerAdapter != null) {
            pagerAdapter.setSelectionState(isSelectionMode, selectedIds);
        }
    }

    private void updateMoveButtonLabels() {
        StorageType currentType = StorageType.FRIDGE;
        for (String id : selectedIds) {
            FoodItem food = repo.getFood(id);
            if (food != null) {
                currentType = StorageType.from(food.location);
                break;
            } else {
                Leftover leftover = repo.getLeftover(id);
                if (leftover != null) {
                    currentType = StorageType.from(leftover.location);
                    break;
                }
            }
        }

        StorageType prev = getPrevStorage(currentType);
        StorageType next = getNextStorage(currentType);

        View view = getView();
        if (view != null) {
            android.widget.Button btnLeft = view.findViewById(R.id.btn_move_left);
            android.widget.Button btnRight = view.findViewById(R.id.btn_move_right);
            if (btnLeft != null) {
                btnLeft.setText("◀ " + prev.label + getParticle(prev) + " 이동");
            }
            if (btnRight != null) {
                btnRight.setText(next.label + getParticle(next) + " 이동 ▶");
            }
        }
    }

    private String getParticle(StorageType type) {
        return type == StorageType.ROOM ? "으로" : "로";
    }

    private void moveSelectedItems(boolean right) {
        if (selectedIds.isEmpty()) return;
        int count = selectedIds.size();
        StorageType targetType = null;

        for (String id : selectedIds) {
            FoodItem food = repo.getFood(id);
            if (food != null) {
                StorageType current = StorageType.from(food.location);
                StorageType next = right ? getNextStorage(current) : getPrevStorage(current);
                targetType = next;
                food.location = getStorageString(next);
                repo.updateFood(food);
            } else {
                Leftover leftover = repo.getLeftover(id);
                if (leftover != null) {
                    StorageType current = StorageType.from(leftover.location);
                    StorageType next = right ? getNextStorage(current) : getPrevStorage(current);
                    targetType = next;
                    leftover.location = getStorageString(next);
                    repo.updateLeftover(leftover);
                }
            }
        }
        exitSelectionMode();
        refresh();
        String targetName = targetType != null ? targetType.label : "";
        Toast.makeText(requireContext(), count + "개 항목을 [" + targetName + "] (으)로 이동했어요", Toast.LENGTH_SHORT).show();
    }

    private StorageType getNextStorage(StorageType current) {
        switch (current) {
            case FRIDGE: return StorageType.FREEZER;
            case FREEZER: return StorageType.ROOM;
            case ROOM: return StorageType.FRIDGE;
            default: return StorageType.FRIDGE;
        }
    }

    private StorageType getPrevStorage(StorageType current) {
        switch (current) {
            case FRIDGE: return StorageType.ROOM;
            case FREEZER: return StorageType.FRIDGE;
            case ROOM: return StorageType.FREEZER;
            default: return StorageType.FRIDGE;
        }
    }

    private String getStorageString(StorageType type) {
        switch (type) {
            case FREEZER: return "냉동실";
            case ROOM: return "실온";
            case FRIDGE:
            default: return "냉장실";
        }
    }

    private void deleteSelectedItems() {
        if (selectedIds.isEmpty()) return;
        int count = selectedIds.size();
        for (String id : selectedIds) {
            FoodItem food = repo.getFood(id);
            if (food != null) {
                repo.removeFood(id);
            } else {
                repo.removeLeftover(id);
            }
        }
        exitSelectionMode();
        refresh();
        Toast.makeText(requireContext(), count + "개 항목을 삭제했어요", Toast.LENGTH_SHORT).show();
    }

    // ----- FoodMenuBottomSheet.Listener -----
    @Override
    public void onFoodConsumed(String foodId) {   // 남은 양 0% = 다 사용
        repo.removeFood(foodId);   // TODO: 소비 이력(통계)으로 기록
        refresh();
        Toast.makeText(requireContext(), "소비 완료로 처리했어요", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onFoodRemainChanged(String foodId, int percent) {
        FoodItem food = repo.getFood(foodId);
        if (food == null) return;
        food.remainPercent = percent;
        repo.updateFood(food);   // 화면 갱신 + Firestore 저장
        refresh();
        Toast.makeText(requireContext(), "남은 양을 " + percent + "%로 바꿨어요", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onFoodDiscarded(String foodId) {
        repo.removeFood(foodId);   // TODO: 폐기 이력(통계)으로 기록
        refresh();
        Toast.makeText(requireContext(), "폐기 처리했어요", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onShowRecipes(String foodId) {
        ((MainActivity) requireActivity()).switchTab(R.id.nav_recipe);
    }

    // ----- LeftoverBottomSheet.Listener -----
    @Override
    public void onLeftoverFinished(String leftoverId) {
        repo.removeLeftover(leftoverId);
        refresh();
        Toast.makeText(requireContext(), "잘 먹었어요! 🎉", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onLeftoverRemainChanged(String leftoverId, int percent) {
        Leftover leftover = repo.getLeftover(leftoverId);
        if (leftover == null) return;
        leftover.remainPercent = percent;
        repo.updateLeftover(leftover);   // 화면 갱신 + Firestore 저장
        refresh();
        Toast.makeText(requireContext(), "남은 양을 " + percent + "%로 바꿨어요", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onLeftoverDiscarded(String leftoverId) {
        repo.removeLeftover(leftoverId);
        refresh();
        Toast.makeText(requireContext(), "폐기 처리했어요", Toast.LENGTH_SHORT).show();
    }
}
