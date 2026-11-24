package com.savefood.app.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.savefood.app.R;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * ViewPager2 의 페이지 어댑터. 페이지 하나가 보관 위치 하나(StorageType 순서)이고,
 * 각 페이지는 자기 목록을 세로로 스크롤한다. 왼쪽으로 넘기면 냉장고 → 냉동고 → 실온.
 */
final class StoragePagerAdapter extends RecyclerView.Adapter<StoragePagerAdapter.PageVH> {

    private final List<List<HomeEntry>> pages = new ArrayList<>();
    private final HomeEntryAdapter.OnEntryListener listener;
    private boolean isSelectionMode = false;
    private Set<String> selectedIds = new HashSet<>();

    StoragePagerAdapter(HomeEntryAdapter.OnEntryListener listener) {
        this.listener = listener;
        for (int i = 0; i < StorageType.values().length; i++) pages.add(new ArrayList<>());
    }

    /** pages: StorageType 순서대로 이미 기한순 정렬된 목록 */
    void submit(List<List<HomeEntry>> newPages) {
        for (int i = 0; i < pages.size(); i++) {
            pages.set(i, i < newPages.size() ? new ArrayList<>(newPages.get(i)) : new ArrayList<>());
        }
        notifyItemRangeChanged(0, pages.size());
    }

    void setSelectionState(boolean selectionMode, Set<String> selectedIds) {
        this.isSelectionMode = selectionMode;
        this.selectedIds = new HashSet<>(selectedIds);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.page_storage, parent, false);
        return new PageVH(v, listener);
    }

    @Override
    public void onBindViewHolder(@NonNull PageVH h, int position) {
        List<HomeEntry> list = pages.get(position);
        h.adapter.submit(list);
        h.adapter.setSelectionState(isSelectionMode, selectedIds);
        boolean empty = list.isEmpty();
        h.list.setVisibility(empty ? View.GONE : View.VISIBLE);
        h.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        h.empty.setText(StorageType.values()[position].emptyMessage);
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    static final class PageVH extends RecyclerView.ViewHolder {
        final RecyclerView list;
        final TextView empty;
        final HomeEntryAdapter adapter;

        PageVH(@NonNull View v, HomeEntryAdapter.OnEntryListener listener) {
            super(v);
            list = v.findViewById(R.id.rv_page);
            empty = v.findViewById(R.id.tv_empty);
            adapter = new HomeEntryAdapter(listener);
            list.setLayoutManager(new LinearLayoutManager(v.getContext()));
            list.setAdapter(adapter);
        }
    }
}
