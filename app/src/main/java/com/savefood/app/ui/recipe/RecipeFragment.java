package com.savefood.app.ui.recipe;

import android.content.Intent;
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

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.savefood.app.R;
import com.savefood.app.data.FoodRepository;
import com.savefood.app.data.RecipeRecommender;
import com.savefood.app.model.Recipe;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Recipe list sorted by owned / expiring foods / 보유·임박 재료 기준 레시피 추천 목록
 */
public class RecipeFragment extends Fragment implements RecipeAdapter.OnRecipeListener {

    private RecipeSortPagerAdapter pagerAdapter;
    private ViewPager2 pager;
    private ChipGroup chipGroupFilter;
    private TextView tvCount;

    private FloatingActionButton fabAddRecipe;
    private View layoutBatchAction;
    private TextView tvSelectedCount;

    private boolean isSelectionMode = false;
    private final Set<String> selectedIds = new HashSet<>();
    private OnBackPressedCallback onBackPressedCallback;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_recipe, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvCount = view.findViewById(R.id.tv_count);
        fabAddRecipe = view.findViewById(R.id.fab_add_recipe);
        layoutBatchAction = view.findViewById(R.id.layout_batch_action);
        tvSelectedCount = view.findViewById(R.id.tv_selected_count);
        chipGroupFilter = view.findViewById(R.id.chip_group_filter);

        pager = view.findViewById(R.id.pager_recipe);
        pagerAdapter = new RecipeSortPagerAdapter(this);
        pager.setAdapter(pagerAdapter);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateSortFromPage(position);
            }
        });

        // 레시피 직접 추가 (저장 후 돌아오면 onResume 에서 갱신)
        fabAddRecipe.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AddRecipeActivity.class)));

        view.findViewById(R.id.btn_batch_delete).setOnClickListener(v -> deleteSelectedRecipes());
        view.findViewById(R.id.btn_batch_cancel).setOnClickListener(v -> exitSelectionMode());

        onBackPressedCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                exitSelectionMode();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), onBackPressedCallback);

        // Filter chips -> sort type / 필터 칩 → 뷰페이저 페이지 전환
        chipGroupFilter.setOnCheckedStateChangeListener((chipGroup, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int checkedId = checkedIds.get(0);
            int page = checkedId == R.id.chip_quick ? 1
                    : checkedId == R.id.chip_least_missing ? 2 : 0;
            if (pager.getCurrentItem() != page) {
                pager.setCurrentItem(page, true);
            }
        });
    }

    private void updateSortFromPage(int position) {
        if (position == 1) {
            chipGroupFilter.check(R.id.chip_quick);
        } else if (position == 2) {
            chipGroupFilter.check(R.id.chip_least_missing);
        } else {
            chipGroupFilter.check(R.id.chip_urgent);
        }
        refresh();
    }

    // Firestore 에서 레시피·식품이 늦게 도착하거나 AI 추천 레시피가 저장되면 다시 그림
    private final Runnable onRepoChanged = this::refresh;

    @Override
    public void onStart() {
        super.onStart();
        FoodRepository.get().addOnChangeListener(onRepoChanged);
    }

    @Override
    public void onStop() {
        super.onStop();
        FoodRepository.get().removeOnChangeListener(onRepoChanged);
    }

    // Refresh after scan / 스캔 후 돌아오면 갱신
    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    // Recalculate and show list / 다시 계산해서 목록 표시
    private void refresh() {
        if (pagerAdapter == null || getView() == null) return;
        FoodRepository repo = FoodRepository.get();
        List<Recipe> listUrgent = RecipeRecommender.recommend(repo.getRecipes(), repo.getFoods(), RecipeRecommender.Sort.URGENT_FIRST);
        List<Recipe> listQuick = RecipeRecommender.recommend(repo.getRecipes(), repo.getFoods(), RecipeRecommender.Sort.QUICK);
        List<Recipe> listMissing = RecipeRecommender.recommend(repo.getRecipes(), repo.getFoods(), RecipeRecommender.Sort.LEAST_MISSING);

        pagerAdapter.submit(Arrays.asList(listUrgent, listQuick, listMissing));

        int currentPos = pager.getCurrentItem();
        int currentSize = currentPos == 1 ? listQuick.size() : currentPos == 2 ? listMissing.size() : listUrgent.size();
        tvCount.setText("맞춤 추천 " + currentSize + "개");
        pagerAdapter.setSelectionState(isSelectionMode, selectedIds);
    }

    // ----- RecipeAdapter.OnRecipeListener -----
    @Override
    public void onClick(Recipe recipe) {
        if (isSelectionMode) {
            toggleSelection(recipe);
        } else {
            Intent intent = new Intent(requireContext(), RecipeDetailActivity.class);
            intent.putExtra(RecipeDetailActivity.EXTRA_RECIPE_ID, recipe.id);
            startActivity(intent);
        }
    }

    @Override
    public void onLongClick(Recipe recipe) {
        if (!isSelectionMode) {
            enterSelectionMode(recipe);
        } else {
            toggleSelection(recipe);
        }
    }

    private void enterSelectionMode(Recipe recipe) {
        isSelectionMode = true;
        selectedIds.clear();
        selectedIds.add(recipe.id);
        refreshSelectionState();
        onBackPressedCallback.setEnabled(true);
    }

    private void toggleSelection(Recipe recipe) {
        if (selectedIds.contains(recipe.id)) {
            selectedIds.remove(recipe.id);
        } else {
            selectedIds.add(recipe.id);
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
        fabAddRecipe.setVisibility(isSelectionMode ? View.GONE : View.VISIBLE);
        if (pagerAdapter != null) {
            pagerAdapter.setSelectionState(isSelectionMode, selectedIds);
        }
    }

    private void deleteSelectedRecipes() {
        if (selectedIds.isEmpty()) return;
        int count = selectedIds.size();
        FoodRepository repo = FoodRepository.get();
        for (String id : selectedIds) {
            repo.removeRecipe(id);
        }
        exitSelectionMode();
        refresh();
        Toast.makeText(requireContext(), count + "개의 레시피를 삭제했어요", Toast.LENGTH_SHORT).show();
    }
}
