package com.savefood.app.model;

import java.util.ArrayList;
import java.util.List;

public class Recipe {
    public String id;
    public String name;
    public String emoji;
    public int minutes;
    public int servings;
    public String difficulty;                       // 쉬움 / 보통 / 어려움
    public List<String> usedFoods = new ArrayList<>(); // 사용되는 임박 재료 이름(칩)
    public int score;                               // Recommend score / 추천 점수
    public boolean custom;                          // 사용자가 직접 추가한 레시피
    public List<Ingredient> ingredients = new ArrayList<>();
    public List<Step> steps = new ArrayList<>();

    // 유튜브 영상 (videoId 가 있으면 앱 안에서 재생, 없으면 검색 링크)
    public String videoId;
    public String videoTitle;
    public String videoQuery;

    public boolean hasVideo() {
        return videoId != null && !videoId.isEmpty();
    }

    /** 검색어가 없으면 "요리 이름 + 레시피" */
    public String searchQuery() {
        if (videoQuery != null && !videoQuery.trim().isEmpty()) return videoQuery.trim();
        return (name == null ? "" : name.trim()) + " 레시피";
    }

    /** 영상이 있으면 영상 주소, 없으면 유튜브 검색 결과 주소 */
    public String videoUrl() {
        if (hasVideo()) return "https://www.youtube.com/watch?v=" + videoId;
        try {
            return "https://www.youtube.com/results?search_query="
                    + java.net.URLEncoder.encode(searchQuery(), "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "https://www.youtube.com";
        }
    }

    public static class Ingredient {
        public String foodName;   // 푸드 이름 매칭
        public String amount;
        public boolean have;      // 있다 | 없다

        public Ingredient(String foodName, String amount) {
            this.foodName = foodName;
            this.amount = amount;
        }
        public String display() { return (foodName + " " + amount).trim(); }
    }

    public static class Step {
        public String title;
        public int minutes;
        public String description;

        public Step(String title, int minutes, String description) {
            this.title = title;
            this.minutes = minutes;
            this.description = description;
        }
    }

    public int haveCount() {
        int c = 0;
        for (Ingredient i : ingredients) if (i.have) c++;
        return c;
    }

    public int totalCount() {
        return ingredients.size();
    }
}
