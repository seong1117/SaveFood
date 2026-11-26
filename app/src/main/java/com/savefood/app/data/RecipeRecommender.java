package com.savefood.app.data;

import com.savefood.app.model.FoodItem;
import com.savefood.app.model.Recipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class RecipeRecommender {

    // Sort options / 정렬 기준
    public enum Sort { URGENT_FIRST, QUICK, LEAST_MISSING }

    // Clean name for matching: remove (..) and spaces / 매칭용 이름 정리: 괄호·공백 제거
    static String normalize(String text) {
        return text.replaceAll("\\(.*?\\)", "").replaceAll("\\s+", "").trim();
    }

    // 재료 이름과 맞는 보유 식품 찾기 (없으면 null)
    public static FoodItem findMatch(String ingredientFoodName, List<FoodItem> foods) {
        String ingredientName = normalize(ingredientFoodName == null ? "" : ingredientFoodName);
        if (ingredientName.isEmpty()) return null;
        for (FoodItem food : foods) {
            String foodName = normalize(food.name);
            // 이름이 비면 contains("")가 항상 true이므로 건너뜀
            if (foodName.isEmpty()) continue;
            if (foodName.contains(ingredientName) || ingredientName.contains(foodName)) return food;
        }
        return null;
    }

    // Calculate score for each recipe / 레시피별 점수 계산
    public static void evaluate(Recipe recipe, List<FoodItem> foods) {
        recipe.usedFoods.clear();
        recipe.score = 0;
        int missingCount = 0;
        for (Recipe.Ingredient ingredient : recipe.ingredients) {
            FoodItem matchedFood = findMatch(ingredient.foodName, foods);
            ingredient.have = matchedFood != null;
            if (matchedFood == null) {
                missingCount++;
                continue;
            }
            long daysLeft = matchedFood.getDDay();
            if (daysLeft <= 3) {                    // Expiring soon / 소비기한 임박 재료
                recipe.usedFoods.add(ingredient.foodName);
                recipe.score += Math.max(1, 4 - daysLeft) * 10;
            }
        }
        recipe.score -= missingCount * 5;   // Minus for missing items / 부족 재료 감점
    }

    /** 보유 중인 재료 중 가장 빠른 유통기한(D-Day)을 구한다. 없으면 Long.MAX_VALUE */
    private static long minOwnedDDay(Recipe recipe, List<FoodItem> foods) {
        long minDDay = Long.MAX_VALUE;
        for (Recipe.Ingredient ing : recipe.ingredients) {
            if (!ing.have) continue;
            FoodItem food = findMatch(ing.foodName, foods);
            if (food != null) {
                minDDay = Math.min(minDDay, food.getDDay());
            }
        }
        return minDDay;
    }

    // Score and sort recipes / 점수 계산 후 정렬
    public static List<Recipe> recommend(List<Recipe> recipes, List<FoodItem> foods, Sort sort) {
        for (Recipe recipe : recipes) evaluate(recipe, foods);
        List<Recipe> result = new ArrayList<>(recipes);

        switch (sort) {
            case QUICK:
                // 2. 빠른 조리 우선: 조리 시간 짧은 순 (minutes 오름차순), 동률이면 보유 재료 많은 순
                result.sort(Comparator
                        .comparingInt((Recipe r) -> r.minutes)
                        .thenComparingInt(r -> -r.haveCount())
                        .thenComparing(r -> -r.score));
                break;
            case LEAST_MISSING:
                // 3. 부족 재료 적은 순: 보유하지 않은 재료가 적은 순 (totalCount - haveCount 오름차순), 동률이면 조리시간 짧은 순
                result.sort(Comparator
                        .comparingInt((Recipe r) -> r.totalCount() - r.haveCount())
                        .thenComparingInt(r -> r.minutes)
                        .thenComparing(r -> -r.score));
                break;
            case URGENT_FIRST:
            default:
                // 1. 임박 재료 우선: 보유하고 있는 재료 중 유통기한이 가장 빠른 레시피 순 (minOwnedDDay 오름차순), 동률이면 부족 재료 적은 순 / 조리시간 짧은 순
                result.sort(Comparator
                        .comparingLong((Recipe r) -> minOwnedDDay(r, foods))
                        .thenComparingInt(r -> r.totalCount() - r.haveCount())
                        .thenComparingInt(r -> r.minutes));
                break;
        }
        return result;
    }
}
