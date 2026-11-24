package com.savefood.app.ui.home;

import androidx.annotation.Nullable;

/**
 * 남은 양(%) 조절에 쓰는 단계와 문구. 안드로이드에 의존하지 않는 순수 자바라 단위 테스트가 쉽다.
 * 식품 메뉴와 남은 요리 메뉴가 같은 단계·같은 문구를 쓰도록 여기서 한 번만 정의한다.
 */
final class RemainLevels {
    private RemainLevels() { }

    /** 선택할 수 있는 단계 (왼쪽부터 표시 순서) */
    static final int[] LEVELS = {0, 25, 50, 75, 100};

    /** 임의의 값을 가장 가까운 단계로 맞춘다. 범위를 벗어나면 0~100 으로 자른다. */
    static int snap(int percent) {
        int p = Math.max(0, Math.min(100, percent));
        int best = LEVELS[0];
        for (int level : LEVELS) {
            if (Math.abs(level - p) < Math.abs(best - p)) best = level;
        }
        return best;
    }

    /** LEVELS 안에서의 위치. 단계가 아니면 -1 */
    static int indexOf(int level) {
        for (int i = 0; i < LEVELS.length; i++) if (LEVELS[i] == level) return i;
        return -1;
    }

    /**
     * 변경 미리보기 문구 (레시피 재료 차감 화면의 "보유 4개 → 2개 남음" 과 같은 느낌).
     * @param zeroText 0% 를 골랐을 때 보여줄 말 (예: "다 사용 (목록에서 삭제)")
     */
    static String previewText(int from, int to, String zeroText) {
        if (from == to) return "현재 남은 양 " + from + "%";
        if (to == 0) return "남은 양 " + from + "% → " + zeroText;
        return "남은 양 " + from + "% → " + to + "%";
    }

    /** 목록 보조 문구에 붙일 조각. 100% 면 아무것도 붙이지 않는다(null). */
    @Nullable
    static String listText(int percent) {
        return percent >= 100 ? null : "남은 양 " + Math.max(0, percent) + "%";
    }
}
