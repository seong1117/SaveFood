package com.savefood.app.ui.onboarding;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 온보딩에서 고른 항목 모음. 고른 순서를 유지한다. (안드로이드 비의존) */
final class OnboardingSelection {

    private final Set<String> items = new LinkedHashSet<>();

    void set(String key, boolean selected) {
        if (selected) items.add(key);
        else items.remove(key);
    }

    boolean contains(String key) {
        return items.contains(key);
    }

    void addAll(Collection<String> keys) {
        items.addAll(keys);
    }

    int size() {
        return items.size();
    }

    @NonNull
    List<String> list() {
        return new ArrayList<>(items);
    }
}
