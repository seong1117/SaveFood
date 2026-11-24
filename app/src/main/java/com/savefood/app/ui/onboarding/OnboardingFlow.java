package com.savefood.app.ui.onboarding;

/**
 * 온보딩 화면 흐름 규칙: 소개 4장 → 자주 먹는 식품 → 자주 해 먹는 요리 유형.
 * 페이지 종류와 버튼 문구를 정한다. (안드로이드 비의존)
 */
final class OnboardingFlow {
    private OnboardingFlow() { }

    static final int KIND_INTRO = 0;
    static final int KIND_FOODS = 1;
    static final int KIND_TYPES = 2;

    static final int INTRO_COUNT = 4;
    static final int PAGE_FOODS = INTRO_COUNT;        // 4
    static final int PAGE_TYPES = INTRO_COUNT + 1;    // 5
    static final int PAGE_COUNT = INTRO_COUNT + 2;    // 6

    static int kind(int page) {
        if (page == PAGE_FOODS) return KIND_FOODS;
        if (page == PAGE_TYPES) return KIND_TYPES;
        return KIND_INTRO;
    }

    static boolean isLast(int page) {
        return page >= PAGE_COUNT - 1;
    }

    /** 마지막 페이지의 버튼: 가입 직후면 "시작하기", 설정에서 열었으면 "저장" */
    static String nextLabel(int page, boolean fromSignup) {
        if (!isLast(page)) return "다음";
        return fromSignup ? "시작하기" : "저장";
    }

    /** 가입 직후: 건너뛰고 바로 시작 / 설정에서 열었을 때: 저장하지 않고 닫기 */
    static String skipLabel(boolean fromSignup) {
        return fromSignup ? "건너뛰기" : "닫기";
    }

    static boolean showSkip(int page) {
        return !isLast(page);
    }

    static int clampStart(int page) {
        return Math.max(0, Math.min(PAGE_COUNT - 1, page));
    }
}
