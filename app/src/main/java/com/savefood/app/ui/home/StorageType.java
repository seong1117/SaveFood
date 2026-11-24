package com.savefood.app.ui.home;

import androidx.annotation.Nullable;

/**
 * 홈 화면의 보관 위치 구분. 선언 순서가 곧 페이지(탭) 순서다: 냉장고 → 냉동고 → 실온.
 * FoodItem / Leftover 의 location 문자열("냉장실", "냉동실", "실온", 예전 데이터의 "냉장실 · 문 선반" 등)을 분류한다.
 */
enum StorageType {
    FRIDGE("냉장고", "냉장고에 보관 중인 식품이 없어요"),
    FREEZER("냉동고", "냉동고에 보관 중인 식품이 없어요"),
    ROOM("실온", "실온에 보관 중인 식품이 없어요");

    final String label;
    final String emptyMessage;

    StorageType(String label, String emptyMessage) {
        this.label = label;
        this.emptyMessage = emptyMessage;
    }

    /** 위치 문자열이 비어 있거나 알 수 없으면 냉장고로 본다. ("냉동"을 먼저 검사해야 한다) */
    static StorageType from(@Nullable String location) {
        if (location == null) return FRIDGE;
        if (location.contains("냉동")) return FREEZER;
        if (location.contains("실온")) return ROOM;
        return FRIDGE;
    }
}
