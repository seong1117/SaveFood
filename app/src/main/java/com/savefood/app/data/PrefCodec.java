package com.savefood.app.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 문자열 목록을 SharedPreferences 한 칸에 저장하기 위한 변환. 순서는 유지하고 중복·빈 값은 버린다.
 * 안드로이드에 의존하지 않는 순수 자바.
 */
public final class PrefCodec {
    private PrefCodec() { }

    private static final String SEP = "\n";

    @NonNull
    public static String encode(@Nullable List<String> items) {
        return String.join(SEP, clean(items));
    }

    @NonNull
    public static List<String> decode(@Nullable String text) {
        if (text == null || text.isEmpty()) return new ArrayList<>();
        List<String> raw = new ArrayList<>();
        for (String s : text.split(SEP)) raw.add(s);
        return new ArrayList<>(clean(raw));
    }

    private static Set<String> clean(@Nullable List<String> items) {
        Set<String> result = new LinkedHashSet<>();
        if (items == null) return result;
        for (String s : items) {
            if (s == null) continue;
            String t = s.trim();
            if (!t.isEmpty()) result.add(t);
        }
        return result;
    }
}
