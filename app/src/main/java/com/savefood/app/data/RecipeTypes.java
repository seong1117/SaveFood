package com.savefood.app.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * "자주 해 먹는 요리 유형"과 유형별 대표 요리. 온보딩에서 유형을 고르고,
 * 레시피 추가 화면에서는 고른 유형의 대표 요리를 칩으로 보여줘 이름 입력을 줄인다.
 * 안드로이드에 의존하지 않는 순수 자바.
 */
public final class RecipeTypes {
    private RecipeTypes() { }

    public static final class Type {
        public final String id;
        public final String label;
        public final String emoji;
        public final List<String> dishes;

        Type(String id, String label, String emoji, String... dishes) {
            this.id = id;
            this.label = label;
            this.emoji = emoji;
            this.dishes = Collections.unmodifiableList(Arrays.asList(dishes));
        }
    }

    // id 는 저장되는 값이므로 바꾸지 말 것 (라벨·대표 요리는 자유롭게 수정 가능)
    private static final Type[] TYPES = {
            new Type("korean", "한식", "🍚", "김치찌개", "된장찌개", "제육볶음", "불고기", "비빔밥"),
            new Type("soup", "국 · 찌개", "🍲", "미역국", "순두부찌개", "부대찌개", "계란국", "콩나물국"),
            new Type("stirfry", "볶음 · 구이", "🍳", "계란말이", "감자볶음", "오징어볶음", "고등어구이", "닭갈비"),
            new Type("western", "양식", "🥩", "오므라이스", "치킨 스테이크", "감자 그라탱", "토마토 리조또", "크림 스튜"),
            new Type("noodle", "면 · 파스타", "🍝", "토마토 파스타", "크림 파스타", "잔치국수", "비빔국수", "볶음우동"),
            new Type("japanese", "일식", "🍣", "연어 덮밥", "규동", "오야코동", "일본식 카레", "어묵탕"),
            new Type("chinese", "중식", "🥟", "마파두부", "짜장면", "탕수육", "토마토 계란볶음", "잡채밥"),
            new Type("salad", "샐러드 · 건강식", "🥗", "닭가슴살 샐러드", "연어 아보카도 볼", "그릭요거트 볼", "단호박 샐러드", "두부 샐러드"),
            new Type("quick", "간단한 한 끼", "⏱️", "계란 볶음밥", "김치볶음밥", "참치마요 덮밥", "토스트", "샌드위치"),
            new Type("snack", "간식 · 디저트", "🍰", "프렌치토스트", "바나나 팬케이크", "고구마 맛탕", "블루베리 스무디", "계란빵"),
    };

    @NonNull
    public static List<Type> all() {
        return Collections.unmodifiableList(Arrays.asList(TYPES));
    }

    @Nullable
    public static Type find(@Nullable String id) {
        if (id == null) return null;
        for (Type t : TYPES) if (t.id.equals(id)) return t;
        return null;
    }

    /**
     * 고른 유형들의 대표 요리를 번갈아 가며 모은다 (한 유형이 목록을 독차지하지 않도록).
     * 알 수 없는 id 는 건너뛰고, 중복은 한 번만 넣으며, 최대 max 개.
     */
    @NonNull
    public static List<String> dishesFor(@Nullable List<String> typeIds, int max) {
        List<List<String>> lists = new ArrayList<>();
        if (typeIds != null) {
            for (String id : typeIds) {
                Type t = find(id);
                if (t != null) lists.add(t.dishes);
            }
        }
        Set<String> result = new LinkedHashSet<>();
        for (int round = 0; result.size() < max; round++) {
            boolean any = false;
            for (List<String> dishes : lists) {
                if (round < dishes.size()) {
                    any = true;
                    result.add(dishes.get(round));
                    if (result.size() >= max) break;
                }
            }
            if (!any) break;
        }
        return new ArrayList<>(result);
    }
}
