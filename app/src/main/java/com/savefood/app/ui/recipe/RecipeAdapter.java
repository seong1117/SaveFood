package com.savefood.app.ui.recipe;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.savefood.app.R;
import com.savefood.app.model.Recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class RecipeAdapter extends RecyclerView.Adapter<RecipeAdapter.VH> {

    public interface OnRecipeListener {
        void onClick(Recipe recipe);
        void onLongClick(Recipe recipe);
    }

    private List<Recipe> items = new ArrayList<>();
    private final OnRecipeListener listener;
    private boolean isSelectionMode = false;
    private Set<String> selectedIds = new HashSet<>();

    public RecipeAdapter(OnRecipeListener listener) {
        this.listener = listener;
    }

    public void submit(List<Recipe> list) {
        items = new ArrayList<>(list);
        notifyDataSetChanged();
    }

    public void setSelectionState(boolean selectionMode, Set<String> selectedIds) {
        this.isSelectionMode = selectionMode;
        this.selectedIds = new HashSet<>(selectedIds);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_recipe, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Recipe r = items.get(position);
        h.emoji.setText(r.emoji);
        h.name.setText(r.name);
        h.have.setText("재료 " + r.haveCount() + "/" + r.totalCount() + " 보유");
        h.meta.setText("⏱ " + r.minutes + "분 · 난이도 " + r.difficulty);

        h.chips.removeAllViews();
        for (String used : r.usedFoods) {
            Chip chip = new Chip(h.itemView.getContext());
            chip.setText(used);
            chip.setClickable(false);
            chip.setCheckable(false);
            chip.setChipBackgroundColorResource(R.color.red_light);
            chip.setTextColor(h.itemView.getContext().getColor(R.color.red));
            h.chips.addView(chip);
        }

        boolean selected = selectedIds.contains(r.id);
        if (isSelectionMode) {
            h.checkbox.setVisibility(View.VISIBLE);
            h.checkbox.setChecked(selected);
            h.itemView.setAlpha(selected ? 1.0f : 0.7f);
        } else {
            h.checkbox.setVisibility(View.GONE);
            h.itemView.setAlpha(1.0f);
        }

        h.itemView.setOnClickListener(v -> listener.onClick(r));
        h.itemView.setOnLongClickListener(v -> {
            listener.onLongClick(r);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView emoji, name, have, meta;
        final ChipGroup chips;
        final CheckBox checkbox;

        VH(@NonNull View v) {
            super(v);
            emoji = v.findViewById(R.id.tv_emoji);
            name = v.findViewById(R.id.tv_name);
            have = v.findViewById(R.id.tv_have);
            meta = v.findViewById(R.id.tv_meta);
            chips = v.findViewById(R.id.chips_used);
            checkbox = v.findViewById(R.id.checkbox);
        }
    }
}
