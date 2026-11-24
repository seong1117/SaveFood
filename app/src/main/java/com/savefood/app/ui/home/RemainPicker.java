package com.savefood.app.ui.home;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.savefood.app.R;
import com.savefood.app.util.UiUtils;

import java.time.LocalDate;

/**
 * "남은 양 조절" 선택기 (0% / 25% / 50% / 75% / 100%).
 * view_remain_picker.xml 을 include 한 화면에서 쓰며, 식품 메뉴와 남은 요리 메뉴가 똑같이 사용한다.
 *
 * 동작: 단계를 고르면 아래에 변경 미리보기가 나오고, [적용] 을 눌러야 실제로 반영된다.
 *       현재 값과 같은 단계를 고른 상태에서는 [적용] 이 꺼져 있다. 0% 는 "다 사용"이라 목록에서 삭제된다.
 */
final class RemainPicker {

    interface OnApply {
        void onApply(int percent, LocalDate newDate);
    }

    private final Context context;
    private final TextView preview;
    private final MaterialButton apply;
    private final String zeroText;
    private final int currentPercent;
    private final LocalDate currentDate;

    private int selectedPercent;
    private LocalDate selectedDate;

    /**
     * @param root           picker 가 들어 있는 화면의 루트 뷰
     * @param currentPercent 지금 저장된 남은 양(%)
     * @param currentDate    지금 저장된 기한 (소비기한 또는 안전보관기한)
     * @param unitText       오른쪽 위 보조 문구 (예: "수량 3 기준", "2인분 기준")
     * @param dateLabel      기한 조절 타이틀 텍스트 (예: "소비기한 조절", "안전 보관 기한 조절")
     * @param zeroText       0% 를 골랐을 때의 미리보기 문구
     */
    RemainPicker(View root, int currentPercent, LocalDate currentDate, String unitText,
                 String dateLabel, String zeroText, OnApply callback) {
        this.context = root.getContext();
        this.zeroText = zeroText;
        this.currentPercent = RemainLevels.snap(currentPercent);
        this.selectedPercent = this.currentPercent;
        this.currentDate = currentDate != null ? currentDate : LocalDate.now();
        this.selectedDate = this.currentDate;

        ((TextView) root.findViewById(R.id.tv_remain_unit)).setText(unitText);
        ((TextView) root.findViewById(R.id.tv_date_label)).setText(dateLabel);
        preview = root.findViewById(R.id.tv_remain_preview);
        apply = root.findViewById(R.id.btn_remain_apply);

        // 슬라이더 초기화 (0, 25, 50, 75, 100)
        com.google.android.material.slider.Slider slider = root.findViewById(R.id.slider_remain);
        slider.setValue(this.selectedPercent);
        slider.addOnChangeListener((slider1, value, fromUser) -> {
            if (fromUser) {
                selectedPercent = RemainLevels.snap((int) value);
                refresh();
            }
        });

        // 날짜 조절 버튼
        TextView tvDateValue = root.findViewById(R.id.tv_date_value);
        root.findViewById(R.id.btn_date_minus).setOnClickListener(v -> {
            selectedDate = selectedDate.minusDays(1);
            refresh();
        });
        root.findViewById(R.id.btn_date_plus).setOnClickListener(v -> {
            selectedDate = selectedDate.plusDays(1);
            refresh();
        });

        apply.setOnClickListener(v -> callback.onApply(selectedPercent, selectedDate));
        refresh();
    }

    private void refresh() {
        TextView tvDateValue = ((View) preview.getParent()).findViewById(R.id.tv_date_value);
        if (tvDateValue != null) {
            tvDateValue.setText(UiUtils.formatDate(selectedDate));
            tvDateValue.setTextColor(context.getColor(
                    selectedDate.equals(currentDate) ? R.color.text_primary : R.color.green_dark));
        }

        String percentPreview = RemainLevels.previewText(currentPercent, selectedPercent, zeroText);
        String datePreview = selectedDate.equals(currentDate) ? "" : " (기한: " + UiUtils.formatDate(currentDate) + " → " + UiUtils.formatDate(selectedDate) + ")";
        preview.setText(percentPreview + datePreview);

        boolean changed = (selectedPercent != currentPercent) || !selectedDate.equals(currentDate);
        int color = !changed ? R.color.text_secondary
                : selectedPercent == 0 ? R.color.red : R.color.green_dark;
        preview.setTextColor(context.getColor(color));

        apply.setEnabled(changed);
        apply.setText(selectedPercent == 0 ? "다 먹었어요 · 삭제" : "적용");
    }
}
