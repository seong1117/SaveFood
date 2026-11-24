package com.savefood.app.ui.onboarding;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.savefood.app.R;
import com.savefood.app.data.RecipeTypes;
import com.savefood.app.ui.scan.FoodCatalog;
import com.savefood.app.util.UiUtils;

/**
 * 온보딩 페이지: 소개 4장 + 자주 먹는 식품 고르기 + 자주 해 먹는 요리 유형 고르기.
 * 페이지 구성은 OnboardingFlow, 글과 선택지는 OnboardingContent 가 정한다.
 */
final class OnboardingAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private final OnboardingSelection foods;
    private final OnboardingSelection types;

    OnboardingAdapter(OnboardingSelection foods, OnboardingSelection types) {
        this.foods = foods;
        this.types = types;
    }

    @Override
    public int getItemCount() {
        return OnboardingFlow.PAGE_COUNT;
    }

    @Override
    public int getItemViewType(int position) {
        return OnboardingFlow.kind(position);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == OnboardingFlow.KIND_INTRO) {
            return new IntroVH(inflater.inflate(R.layout.page_onboarding_intro, parent, false));
        }
        return new ChoiceVH(inflater.inflate(R.layout.page_onboarding_choice, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        switch (OnboardingFlow.kind(position)) {
            case OnboardingFlow.KIND_FOODS:
                ((ChoiceVH) holder).bindFoods(foods);
                break;
            case OnboardingFlow.KIND_TYPES:
                ((ChoiceVH) holder).bindTypes(types);
                break;
            default:
                ((IntroVH) holder).bind(OnboardingContent.INTROS[position]);
        }
    }

    // ---------------- 소개 ----------------
    static final class IntroVH extends RecyclerView.ViewHolder {
        private final TextView emoji, title, body;
        private final LinearLayout points;

        IntroVH(@NonNull View v) {
            super(v);
            emoji = v.findViewById(R.id.tv_emoji);
            title = v.findViewById(R.id.tv_title);
            body = v.findViewById(R.id.tv_body);
            points = v.findViewById(R.id.layout_points);
        }

        void bind(OnboardingContent.Intro intro) {
            emoji.setText(intro.emoji);
            title.setText(intro.title);
            body.setText(intro.body);

            Context context = itemView.getContext();
            points.removeAllViews();
            for (int i = 0; i < intro.points.length; i++) {
                TextView tv = new TextView(context);
                tv.setText("✔  " + intro.points[i]);
                tv.setTextSize(14);
                tv.setTextColor(context.getColor(R.color.text_primary));
                tv.setLineSpacing(UiUtils.dp(context, 2), 1f);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) lp.topMargin = UiUtils.dp(context, 10);
                points.addView(tv, lp);
            }
        }
    }

    // ---------------- 고르기 ----------------
    static final class ChoiceVH extends RecyclerView.ViewHolder {
        private final TextView title, subtitle, count;
        private final LinearLayout groups;

        ChoiceVH(@NonNull View v) {
            super(v);
            title = v.findViewById(R.id.tv_title);
            subtitle = v.findViewById(R.id.tv_subtitle);
            count = v.findViewById(R.id.tv_count);
            groups = v.findViewById(R.id.layout_groups);
        }

        void bindFoods(OnboardingSelection selection) {
            title.setText(OnboardingContent.FOODS_TITLE);
            subtitle.setText(OnboardingContent.FOODS_SUBTITLE);
            groups.removeAllViews();
            for (OnboardingContent.FoodGroup group : OnboardingContent.FOOD_GROUPS) {
                addGroupTitle(group.title);
                ChipGroup chips = newChipGroup();
                for (String name : group.foods) {
                    addChip(chips, selection, name, FoodCatalog.emojiFor(name) + " " + name);
                }
            }
            updateCount(selection);
        }

        void bindTypes(OnboardingSelection selection) {
            title.setText(OnboardingContent.TYPES_TITLE);
            subtitle.setText(OnboardingContent.TYPES_SUBTITLE);
            groups.removeAllViews();
            ChipGroup chips = newChipGroup();
            for (RecipeTypes.Type type : RecipeTypes.all()) {
                addChip(chips, selection, type.id, type.emoji + " " + type.label);
            }
            updateCount(selection);
        }

        private void addGroupTitle(String text) {
            Context context = itemView.getContext();
            TextView tv = new TextView(context);
            tv.setText(text);
            tv.setTextSize(15);
            tv.setTypeface(tv.getTypeface(), android.graphics.Typeface.BOLD);
            tv.setTextColor(context.getColor(R.color.text_primary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = UiUtils.dp(context, 20);
            groups.addView(tv, lp);
        }

        private ChipGroup newChipGroup() {
            ChipGroup chips = new ChipGroup(itemView.getContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = UiUtils.dp(itemView.getContext(), 8);
            groups.addView(chips, lp);
            return chips;
        }

        private void addChip(ChipGroup parent, OnboardingSelection selection, String key, String label) {
            Chip chip = (Chip) LayoutInflater.from(itemView.getContext())
                    .inflate(R.layout.item_chip_filter, parent, false);
            chip.setText(label);
            chip.setChecked(selection.contains(key));          // 리스너를 달기 전에 현재 선택 표시
            chip.setOnCheckedChangeListener((button, checked) -> {
                selection.set(key, checked);
                updateCount(selection);
            });
            parent.addView(chip);
        }

        private void updateCount(OnboardingSelection selection) {
            count.setText(selection.size() == 0
                    ? "고르지 않아도 괜찮아요. 나중에 설정에서 바꿀 수 있어요"
                    : selection.size() + "개 선택");
        }
    }
}
