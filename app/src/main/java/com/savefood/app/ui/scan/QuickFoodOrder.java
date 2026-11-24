package com.savefood.app.ui.scan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 스캔 화면 "빠른 선택" 칩의 순서. 온보딩에서 고른 자주 먹는 식품을 맨 앞에, 나머지 품목표는 기존 순서로 잇는다.
 * 안드로이드에 의존하지 않는 순수 자바.
 */
public final class QuickFoodOrder {
    private QuickFoodOrder() { }

    @NonNull
    public static List<String> order(@Nullable List<String> favorites, @NonNull List<String> catalogNames) {
        Set<String> result = new LinkedHashSet<>();
        if (favorites != null) {
            for (String f : favorites) if (f != null && !f.trim().isEmpty()) result.add(f.trim());
        }
        result.addAll(catalogNames);
        return new ArrayList<>(result);
    }
}
