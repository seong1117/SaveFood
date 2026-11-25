package com.savefood.app.ui.onboarding;

/**
 * 온보딩에 나오는 글과 선택지. 문구를 바꾸고 싶으면 이 파일만 고치면 된다.
 * 식품 선택지는 모두 FoodCatalog 에 있어야 한다(소비기한·보관 장소 자동 입력을 위해).
 */
final class OnboardingContent {
    private OnboardingContent() { }

    static final class Intro {
        final String emoji;
        final String title;
        final String body;
        final String[] points;

        Intro(String emoji, String title, String body, String... points) {
            this.emoji = emoji;
            this.title = title;
            this.body = body;
            this.points = points;
        }
    }

    static final Intro[] INTROS = {
            new Intro("🥬", "냉장고 속 식품,\n한눈에 확인해요",
                    "냉장고 · 냉동고 · 실온으로 나눠 소비기한이 빠른 순서대로 모아 보여드려요.",
                    "홈에서 왼쪽으로 넘기면 냉장고 → 냉동고 → 실온",
                    "기한이 임박하면 맨 위 카드로 먼저 알려드려요"),
            new Intro("📸", "마트에서 카트에 담기 전,\n사진 한 번이면 끝",
                    "식품이나 가격표를 찍어 두면 집에 와서 다시 입력하지 않아도 돼요.",
                    "식재료 · 가격표 · 영수증 · 소비기한을 사진으로 인식",
                    "자주 사는 식품은 칩을 누르면 소비기한까지 자동으로 채워져요"),
            new Intro("🍳", "있는 재료로\n오늘 뭐 해 먹을까?",
                    "소비기한이 임박한 재료를 먼저 쓰는 레시피를 추천해 드려요.",
                    "보유한 재료와 부족한 재료를 한눈에 확인",
                    "조리를 마치면 사용한 재료가 자동으로 차감돼요",
                    "나만의 레시피도 직접 추가할 수 있어요"),
            new Intro("🥘", "남은 음식도\n안전하게 먹어요",
                    "조리하고 남은 음식은 안전하게 먹을 수 있는 기한까지 챙겨 드려요.",
                    "남은 양은 슬라이더로 25%씩 간편하게 조절",
                    "소비기한과 보관 기한도 날짜 한 번에 바꿀 수 있어요"),
    };

    static final class FoodGroup {
        final String title;
        final String[] foods;

        FoodGroup(String title, String... foods) {
            this.title = title;
            this.foods = foods;
        }
    }

    static final FoodGroup[] FOOD_GROUPS = {
            new FoodGroup("🥬 채소 · 과일",
                    "양파", "대파", "마늘", "감자", "고구마", "당근", "양배추", "배추", "상추", "시금치",
                    "브로콜리", "버섯", "파프리카", "오이", "토마토", "콩나물",
                    "사과", "바나나", "귤", "딸기", "포도", "수박"),
            new FoodGroup("🥩 육류 · 수산",
                    "삼겹살", "소고기", "닭가슴살", "연어", "고등어", "새우", "햄"),
            new FoodGroup("🥚 계란 · 유제품 · 두부",
                    "계란", "우유", "요거트", "치즈", "두부"),
            new FoodGroup("🍞 가공 · 간편식",
                    "김치", "빵", "만두", "어묵", "아이스크림"),
    };

    static final String FOODS_TITLE = "자주 먹는 식품을\n골라 주세요";
    static final String FOODS_SUBTITLE =
            "여러 개 골라도 좋아요. 스캔 화면에서 칩을 한 번 누르면 바로 등록되고, 소비기한도 자동으로 채워져요.";

    static final String TYPES_TITLE = "자주 해 먹는\n요리 유형은요?";
    static final String TYPES_SUBTITLE =
            "고른 유형의 대표 요리는 AI가 레시피로 채워 레시피 탭에 저장해 드려요.";
}
