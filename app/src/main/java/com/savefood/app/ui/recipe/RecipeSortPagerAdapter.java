package com.savefood.app.ui.recipe;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.savefood.app.R;
import com.savefood.app.model.Recipe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class RecipeSortPagerAdapter extends RecyclerView.Adapter<RecipeSortPagerAdapter.PageVH> {

    private final List<List<Recipe>> pages = new ArrayList<>();
    private final RecipeAdapter.OnRecipeListener listener;
    private boolean isSelectionMode = false;
    private Set<String> selectedIds = new HashSet<>();

    RecipeSortPagerAdapter(RecipeAdapter.OnRecipeListener listener) {
        this.listener = listener;
        for (int i = 0; i < 3; i++) pages.add(new ArrayList<>());
    }

    void submit(List<List<Recipe>> newPages) {
        for (int i = 0; i < pages.size(); i++) {
            pages.set(i, i < newPages.size() ? new ArrayList<>(newPages.get(i)) : new ArrayList<>());
        }
        notifyDataSetChanged();
    }

    void setSelectionState(boolean selectionMode, Set<String> selectedIds) {
        this.isSelectionMode = selectionMode;
        this.selectedIds = new HashSet<>(selectedIds);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.page_recipe_sort, parent, false);
        return new PageVH(v, listener);
    }

    @Override
    public void onBindViewHolder(@NonNull PageVH h, int position) {
        List<Recipe> list = pages.get(position);
        h.adapter.submit(list);
        h.adapter.setSelectionState(isSelectionMode, selectedIds);
        boolean empty = list.isEmpty();
        h.list.setVisibility(empty ? View.GONE : View.VISIBLE);
        h.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        h.empty.setText("해당 조건의 레시피가 없어요");
    }

    @Override
    public int getItemCount() {
        return pages.size();
    }

    static final class PageVH extends RecyclerView.ViewHolder {
        final RecyclerView list;
        final TextView empty;
        final RecipeAdapter adapter;

        PageVH(@NonNull View v, RecipeAdapter.OnRecipeListener listener) {
            super(v);
            list = v.findViewById(R.id.rv_page);
            empty = v.findViewById(R.id.tv_empty);
            adapter = new RecipeAdapter(listener);
            list.setLayoutManager(new LinearLayoutManager(v.getContext()));
            list.setAdapter(adapter);
        }
    }
}
