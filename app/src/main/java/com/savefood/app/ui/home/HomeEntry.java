package com.savefood.app.ui.home;

import androidx.annotation.Nullable;

import com.savefood.app.model.FoodItem;
import com.savefood.app.model.Leftover;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 홈 목록의 한 줄. 식품(FoodItem)과 남은 요리(Leftover)를 구분 없이 한 목록에서 다루기 위한 표시용 모델.
 * 클릭하면 type 에 따라 알맞은 바텀시트(식품 메뉴 / 남은 요리 메뉴)를 연다.
 */
public final class HomeEntry {

    static final int TYPE_FOOD = 0;
    static final int TYPE_LEFTOVER = 1;

    /** 소비기한이 빠른 순. 같은 날이면 이름순. */
    static final Comparator<HomeEntry> BY_EXPIRY =
            Comparator.comparing((HomeEntry e) -> e.expiry).thenComparing(e -> e.name);

    final int type;
    final String id;
    final String emoji;
    final String name;
    final String subtitle;
    final String dDayLabel;
    final String remainText;
    final long dDay;
    final boolean urgent;
    final StorageType storage;
    final LocalDate expiry;

    private HomeEntry(int type, String id, @Nullable String emoji, @Nullable String name, String subtitle,
                      String dDayLabel, String remainText, long dDay, boolean urgent,
                      StorageType storage, @Nullable LocalDate expiry) {
        this.type = type;
        this.id = id;
        this.emoji = emoji == null || emoji.isEmpty() ? "🛒" : emoji;
        this.name = name == null ? "" : name;
        this.subtitle = subtitle;
        this.dDayLabel = dDayLabel;
        this.remainText = remainText;
        this.dDay = dDay;
        this.urgent = urgent;
        this.storage = storage;
        this.expiry = expiry == null ? LocalDate.MAX : expiry;
    }

    /**
     * 항목을 보관 위치별로 나눈다. 결과의 인덱스는 StorageType 순서(냉장고, 냉동고, 실온)이고,
     * 각 목록은 소비기한이 빠른 순이다. 식품과 남은 요리를 구분하지 않고 섞는다.
     */
    static List<List<HomeEntry>> groupByStorage(List<HomeEntry> all) {
        List<HomeEntry> sorted = new ArrayList<>(all);
        Collections.sort(sorted, BY_EXPIRY);

        List<List<HomeEntry>> pages = new ArrayList<>();
        for (int i = 0; i < StorageType.values().length; i++) pages.add(new ArrayList<>());
        for (HomeEntry e : sorted) pages.get(e.storage.ordinal()).add(e);
        return pages;
    }

    /** null/빈 조각은 건너뛰고 " · " 로 잇는다. */
    private static String joinParts(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p);
        }
        return sb.toString();
    }

    static HomeEntry from(FoodItem f) {
        String remain = f.getRemainText();
        return new HomeEntry(TYPE_FOOD, f.id, f.emoji, f.name,
                joinParts("수량 " + f.quantity, RemainLevels.listText(f.remainPercent), remain),
                f.getDDayLabel(), remain, f.getDDay(), f.isUrgent(),
                StorageType.from(f.location), f.expiryDate);
    }

    static HomeEntry from(Leftover l) {
        long d = l.getDDay();
        String remain = l.getRemainText();
        return new HomeEntry(TYPE_LEFTOVER, l.id, l.emoji, l.name,
                joinParts("남은 요리", l.servings + "인분", RemainLevels.listText(l.remainPercent), remain),
                d < 0 ? "D+" + (-d) : "D-" + d, remain, d, d <= 1,
                StorageType.from(l.location), l.safeUntil);
    }
}
