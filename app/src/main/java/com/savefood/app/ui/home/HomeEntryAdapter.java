package com.savefood.app.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.savefood.app.R;
import com.savefood.app.util.UiUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 한 보관 위치(냉장고/냉동고/실온)의 목록. 식품과 남은 요리가 같은 모양의 줄로 섞여 나온다. */
final class HomeEntryAdapter extends RecyclerView.Adapter<HomeEntryAdapter.VH> {

    interface OnEntryListener {
        void onClick(HomeEntry entry);
        void onLongClick(HomeEntry entry);
    }

    private List<HomeEntry> items = new ArrayList<>();
    private final OnEntryListener listener;
    private boolean isSelectionMode = false;
    private Set<String> selectedIds = new HashSet<>();

    HomeEntryAdapter(OnEntryListener listener) {
        this.listener = listener;
    }

    void submit(List<HomeEntry> list) {
        items = new ArrayList<>(list);
        notifyDataSetChanged();
    }

    void setSelectionState(boolean selectionMode, Set<String> selectedIds) {
        this.isSelectionMode = selectionMode;
        this.selectedIds = new HashSet<>(selectedIds);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_food, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        HomeEntry e = items.get(position);
        h.emoji.setText(e.emoji);
        h.name.setText(e.name);
        h.subtitle.setText(e.subtitle);
        h.badge.setText(e.dDayLabel);
        UiUtils.styleBadge(h.badge, e.dDay);

        boolean selected = selectedIds.contains(e.id);
        if (isSelectionMode) {
            h.checkbox.setVisibility(View.VISIBLE);
            h.checkbox.setChecked(selected);
            h.arrow.setVisibility(View.GONE);
            h.itemView.setAlpha(selected ? 1.0f : 0.7f);
        } else {
            h.checkbox.setVisibility(View.GONE);
            h.arrow.setVisibility(View.VISIBLE);
            h.itemView.setAlpha(1.0f);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(e));
        h.itemView.setOnLongClickListener(v -> {
            listener.onLongClick(e);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class VH extends RecyclerView.ViewHolder {
        final TextView emoji, name, subtitle, badge, arrow;
        final CheckBox checkbox;

        VH(@NonNull View v) {
            super(v);
            emoji = v.findViewById(R.id.tv_emoji);
            name = v.findViewById(R.id.tv_name);
            subtitle = v.findViewById(R.id.tv_location);   // item_food.xml 의 보조 문구 칸
            badge = v.findViewById(R.id.tv_badge);
            arrow = v.findViewById(R.id.tv_arrow);
            checkbox = v.findViewById(R.id.checkbox);
        }
    }
}
