package com.savefood.app.data;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.SetOptions;
import com.savefood.app.model.FoodItem;
import com.savefood.app.model.Leftover;
import com.savefood.app.model.Recipe;
import com.savefood.app.model.Substitution;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 데이터 저장소.
 *  - 식품(foods) 및 남은 요리(leftovers): Firestore users/{uid}/foods, users/{uid}/leftovers 와 실시간 동기화
 *  - 레시피: 아직 더미 데이터
 */
public class FoodRepository {

    private static final String TAG = "FoodRepository";

    // Firestore 필드명 (FoodItem)
    private static final String F_NAME = "name";
    private static final String F_EMOJI = "emoji";
    private static final String F_LOCATION = "location";
    private static final String F_QUANTITY = "quantity";
    private static final String F_STATUS = "status";
    private static final String F_REMAIN = "remainPercent";
    private static final String F_REGISTERED = "registeredDate";
    private static final String F_EXPIRY = "expiryDate";
    private static final String F_UPDATED_AT = "updatedAt";
    private static final String F_REMAIN_PERCENT = "remainPercent";

    // Firestore 필드명 (Leftover)
    private static final String F_L_NAME = "name";
    private static final String F_L_EMOJI = "emoji";
    private static final String F_L_SERVINGS = "servings";
    private static final String F_L_COOKED = "cookedDate";
    private static final String F_L_SAFE_UNTIL = "safeUntil";
    private static final String F_L_LOCATION = "location";
    private static final String F_L_ALARM = "alarmOn";
    private static final String F_L_REMAIN = "remainPercent";

    private static FoodRepository instance;

    public static synchronized FoodRepository get() {
        if (instance == null) instance = new FoodRepository();
        return instance;
    }

    private final List<FoodItem> foods = new ArrayList<>();
    private final List<Leftover> leftovers = new ArrayList<>();
    private final List<Recipe> recipes = new ArrayList<>();
    private final RecipeAiClient recipeAi = new RecipeAiClient();
    private final Map<String, List<Substitution>> substitutions = new HashMap<>();

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private ListenerRegistration foodsReg;
    private ListenerRegistration leftoversReg;
    private String currentUid;
    private final List<Runnable> changeListeners = new ArrayList<>();

    private FoodRepository() {
        seed();
        FirebaseAuth.getInstance().addAuthStateListener(auth -> {
            FirebaseUser user = auth.getCurrentUser();
            if (user != null) {
                startFoodsSync(user.getUid());
                startLeftoversSync(user.getUid());
            } else {
                stopFoodsSync();
                stopLeftoversSync();
            }
        });
    }

    public void addOnChangeListener(Runnable listener) {
        if (!changeListeners.contains(listener)) changeListeners.add(listener);
    }

    public void removeOnChangeListener(Runnable listener) {
        changeListeners.remove(listener);
    }

    private void notifyChanged() {
        for (Runnable r : new ArrayList<>(changeListeners)) r.run();
    }

    // ---------- Firestore 동기화 (Foods) ----------
    private CollectionReference foodsRef() {
        return db.collection("users").document(currentUid).collection("foods");
    }

    private void startFoodsSync(String uid) {
        if (uid.equals(currentUid) && foodsReg != null) return;
        stopFoodsSync();
        currentUid = uid;
        startLeftoversSync(uid);

        foodsReg = foodsRef()
                .orderBy(F_EXPIRY, Query.Direction.ASCENDING)
                .addSnapshotListener((snap, e) -> {
                    if (e != null) { Log.e(TAG, "식품 목록 수신 실패", e); return; }
                    if (snap == null) return;

                    foods.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        FoodItem f = fromDoc(d);
                        if (f != null) foods.add(f);
                    }
                    notifyChanged();
                });
    }

    private void stopFoodsSync() {
        if (foodsReg != null) { foodsReg.remove(); foodsReg = null; }
        foods.clear();
        notifyChanged();
    }

    // ---------- Firestore 동기화 (Leftovers) ----------
    private CollectionReference leftoversRef() {
        return db.collection("users").document(currentUid).collection("leftovers");
    }

    private void startLeftoversSync(String uid) {
        if (uid.equals(currentUid) && leftoversReg != null) return;
        if (leftoversReg != null) { leftoversReg.remove(); leftoversReg = null; }

        leftoversReg = leftoversRef()
                .orderBy(F_L_SAFE_UNTIL, Query.Direction.ASCENDING)
                .addSnapshotListener((snap, e) -> {
                    if (e != null) { Log.e(TAG, "남은 요리 목록 수신 실패", e); return; }
                    if (snap == null) return;

                    leftovers.clear();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Leftover l = leftoverFromDoc(d);
                        if (l != null) leftovers.add(l);
                    }
                    notifyChanged();
                });
    }

    private void stopLeftoversSync() {
        if (leftoversReg != null) { leftoversReg.remove(); leftoversReg = null; }
        leftovers.clear();
        notifyChanged();
    }

    // ---------- 식품 ----------
    public List<FoodItem> getFoods() {
        List<FoodItem> copy = new ArrayList<>(foods);
        Collections.sort(copy, (a, b) -> Long.compare(a.getDDay(), b.getDDay()));
        return copy;
    }

    public List<FoodItem> getUrgentFoods() {
        List<FoodItem> result = new ArrayList<>();
        for (FoodItem f : getFoods()) if (f.isUrgent()) result.add(f);
        return result;
    }

    public FoodItem getFood(String id) {
        for (FoodItem f : foods) if (f.id.equals(id)) return f;
        return null;
    }

    public void addFood(FoodItem item) {
        foods.add(item);
        notifyChanged();
        if (currentUid == null) { Log.w(TAG, "로그인 전이라 서버에 저장하지 않음"); return; }

        foodsRef().document(item.id).set(toMap(item))
                .addOnFailureListener(e -> Log.e(TAG, "식품 추가 실패", e));
    }

    public void updateFood(FoodItem item) {
        for (int i = 0; i < foods.size(); i++) {
            if (foods.get(i).id.equals(item.id)) { foods.set(i, item); break; }
        }
        notifyChanged();
        if (currentUid == null) return;

        foodsRef().document(item.id).set(toMap(item), SetOptions.merge())
                .addOnFailureListener(e -> Log.e(TAG, "식품 수정 실패", e));
    }

    public void removeFood(String id) {
        for (int i = 0; i < foods.size(); i++) {
            if (foods.get(i).id.equals(id)) { foods.remove(i); break; }
        }
        notifyChanged();
        if (currentUid == null) return;

        foodsRef().document(id).delete()
                .addOnFailureListener(e -> Log.e(TAG, "식품 삭제 실패", e));
    }

    // ---------- 변환 (FoodItem) ----------
    private static Map<String, Object> toMap(FoodItem f) {
        Map<String, Object> m = new HashMap<>();
        m.put(F_NAME, f.name);
        m.put(F_EMOJI, f.emoji);
        m.put(F_LOCATION, f.location);
        m.put(F_QUANTITY, f.quantity);
        m.put(F_STATUS, f.status);
        m.put(F_REMAIN_PERCENT, f.remainPercent);
        m.put(F_REGISTERED, toTimestamp(f.registeredDate));
        m.put(F_EXPIRY, toTimestamp(f.expiryDate));
        m.put(F_UPDATED_AT, FieldValue.serverTimestamp());
        return m;
    }

    public static FoodItem fromDoc(DocumentSnapshot d) {
        LocalDate expiry = toLocalDate(d.getTimestamp(F_EXPIRY));
        if (expiry == null) { Log.w(TAG, "유통기한 없는 문서 건너뜀: " + d.getId()); return null; }

        LocalDate registered = toLocalDate(d.getTimestamp(F_REGISTERED));
        Long qty = d.getLong(F_QUANTITY);

        FoodItem f = new FoodItem(
                d.getId(),
                d.getString(F_NAME),
                d.getString(F_EMOJI),
                d.getString(F_LOCATION),
                qty == null ? 1 : qty.intValue(),
                registered == null ? LocalDate.now() : registered,
                expiry);

        String status = d.getString(F_STATUS);
        if (status != null) f.status = status;

        Long remain = d.getLong(F_REMAIN_PERCENT);
        if (remain == null) remain = d.getLong(F_REMAIN);
        if (remain != null) f.remainPercent = Math.max(0, Math.min(100, remain.intValue()));
        return f;
    }

    // ---------- 변환 (Leftover) ----------
    private static Map<String, Object> toMap(Leftover l) {
        Map<String, Object> m = new HashMap<>();
        m.put(F_L_NAME, l.name);
        m.put(F_L_EMOJI, l.emoji);
        m.put(F_L_SERVINGS, l.servings);
        m.put(F_L_COOKED, toTimestamp(l.cookedDate));
        m.put(F_L_SAFE_UNTIL, toTimestamp(l.safeUntil));
        m.put(F_L_LOCATION, l.location);
        m.put(F_L_ALARM, l.alarmOn);
        m.put(F_L_REMAIN, l.remainPercent);
        m.put(F_UPDATED_AT, FieldValue.serverTimestamp());
        return m;
    }

    public static Leftover leftoverFromDoc(DocumentSnapshot d) {
        LocalDate safeUntil = toLocalDate(d.getTimestamp(F_L_SAFE_UNTIL));
        if (safeUntil == null) { Log.w(TAG, "안전 보관 기한 없는 남은 요리 문서 건너뜀: " + d.getId()); return null; }

        LocalDate cooked = toLocalDate(d.getTimestamp(F_L_COOKED));
        Long servings = d.getLong(F_L_SERVINGS);

        Leftover l = new Leftover(
                d.getId(),
                d.getString(F_L_NAME),
                d.getString(F_L_EMOJI),
                servings == null ? 1 : servings.intValue(),
                cooked == null ? LocalDate.now() : cooked,
                safeUntil);

        String location = d.getString(F_L_LOCATION);
        if (location != null) l.location = location;

        Boolean alarm = d.getBoolean(F_L_ALARM);
        if (alarm != null) l.alarmOn = alarm;

        Long remain = d.getLong(F_L_REMAIN);
        if (remain != null) l.remainPercent = Math.max(0, Math.min(100, remain.intValue()));

        return l;
    }

    private static Timestamp toTimestamp(LocalDate date) {
        if (date == null) return null;
        return new Timestamp(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()));
    }

    private static LocalDate toLocalDate(Timestamp ts) {
        if (ts == null) return null;
        return ts.toDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }

    // ---------- 남은 요리 ----------
    public List<Leftover> getLeftovers() {
        List<Leftover> copy = new ArrayList<>(leftovers);
        Collections.sort(copy, (a, b) -> Long.compare(a.getDDay(), b.getDDay()));
        return copy;
    }

    public Leftover getLeftover(String id) {
        for (Leftover l : leftovers) if (l.id.equals(id)) return l;
        return null;
    }

    public void addLeftover(Leftover item) {
        leftovers.add(item);
        notifyChanged();
        if (currentUid == null) { Log.w(TAG, "로그인 전이라 서버에 저장하지 않음"); return; }

        leftoversRef().document(item.id).set(toMap(item))
                .addOnFailureListener(e -> Log.e(TAG, "남은 요리 추가 실패", e));
    }

    public void updateLeftover(Leftover item) {
        for (int i = 0; i < leftovers.size(); i++) {
            if (leftovers.get(i).id.equals(item.id)) { leftovers.set(i, item); break; }
        }
        notifyChanged();
        if (currentUid == null) return;

        leftoversRef().document(item.id).set(toMap(item), SetOptions.merge())
                .addOnFailureListener(e -> Log.e(TAG, "남은 요리 수정 실패", e));
    }

    public void removeLeftover(String id) {
        for (int i = 0; i < leftovers.size(); i++) {
            if (leftovers.get(i).id.equals(id)) { leftovers.remove(i); return; }
        }
        notifyChanged();
        if (currentUid == null) return;

        leftoversRef().document(id).delete()
                .addOnFailureListener(e -> Log.e(TAG, "남은 요리 삭제 실패", e));
    }

    // ---------- 레시피 (더미) ----------
    public List<Recipe> getRecipes() {
        return new ArrayList<>(recipes);
    }

    public Recipe getRecipe(String id) {
        for (Recipe r : recipes) if (r.id.equals(id)) return r;
        return null;
    }

    public void addRecipe(Recipe recipe) {
        if (recipe.id == null) recipe.id = uid();
        recipe.custom = true;
        recipes.add(recipe);
    }

    public boolean isRecipeAiAvailable() {
        return RecipeAiClient.isAvailable();
    }

    public void generateRecipeDraft(String dishName, RecipeAiClient.Callback callback) {
        recipeAi.generate(dishName, ownedFoodNames(), callback);
    }

    private List<String> ownedFoodNames() {
        List<String> owned = new ArrayList<>();
        for (FoodItem f : getFoods()) {
            String name = f.name.replaceAll("\\(.*?\\)", "").trim();
            if (!name.isEmpty() && !owned.contains(name)) owned.add(name);
        }
        return owned;
    }

    public void suggestSubstitutes(Recipe recipe, RecipeAiClient.SubstituteCallback callback) {
        List<FoodItem> foods = getFoods();
        RecipeRecommender.evaluate(recipe, foods);
        List<String> missing = new ArrayList<>();
        for (Recipe.Ingredient ing : recipe.ingredients) if (!ing.have) missing.add(ing.foodName);
        if (missing.isEmpty()) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        recipeAi.suggestSubstitutes(recipe, missing, ownedFoodNames(), new RecipeAiClient.SubstituteCallback() {
            @Override
            public void onSuccess(List<Substitution> items) {
                for (Substitution sub : items) {
                    if (!Substitution.SUBSTITUTE.equals(sub.action)) continue;
                    FoodItem food = RecipeRecommender.findMatch(sub.use, getFoods());
                    if (food != null) {
                        sub.useFoodId = food.id;
                    } else {
                        sub.action = Substitution.REQUIRED;
                        sub.use = "";
                        sub.tip = "보유 재료 중에서 대신할 재료를 찾지 못했어요.";
                    }
                }
                substitutions.put(recipe.id, items);
                callback.onSuccess(items);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    public List<Substitution> getSubstitutions(String recipeId) {
        return substitutions.get(recipeId);
    }

    // ---------- 조리 완료 ----------
    /**
     * 조리 완료 처리: 사용한 재료 잔여량(%) 반영(0 이하면 삭제) → 남은 음식 등록.
     * 부족한 재료는 화면에서 차감 목록에 넣지 않으므로 여기서는 보유 식품만 다룸.
     *
     * @param newRemainPercents 식품 id → 조리 후 잔여량 % (바뀐 것만)
     * @param leftover      남은 음식 (없으면 null)
     */
    public void completeCooking(String recipeId, Map<String, Integer> newRemainPercents, Leftover leftover) {
        for (Map.Entry<String, Integer> e : newRemainPercents.entrySet()) {
            FoodItem food = getFood(e.getKey());
            if (food == null) continue;
            if (e.getValue() <= 0) {
                removeFood(food.id);
            } else {
                food.remainPercent = e.getValue();
                updateFood(food);
            }
        }
        if (leftover != null) addLeftover(leftover);
        substitutions.remove(recipeId);
    }

    private void seed() {
        LocalDate today = LocalDate.now();

        leftovers.add(new Leftover(uid(), "토스카나식 마늘 치킨", "🍗", 2, today, today.plusDays(3)));
        leftovers.add(new Leftover(uid(), "구운 브로콜리", "🥦", 1, today.minusDays(1), today.plusDays(2)));

        recipes.add(recipe("r1", "연어 우유 크림 파스타", "🍝", 25, 2, "보통",
                new Recipe.Ingredient[]{ing("연어 필렛", "200g"), ing("우유", "200ml"), ing("파스타면", "100g"),
                        ing("마늘", "3쪽"), ing("파르메산 치즈", "20g")},
                new Recipe.Step[]{step("면 삶기", 10, "끓는 물에 소금을 넣고 파스타면을 8분간 삶아 건져요."),
                        step("연어 굽기", 7, "연어를 한입 크기로 썰어 마늘과 함께 노릇하게 구워요."),
                        step("크림 소스 만들기", 8, "우유를 붓고 졸인 뒤 면을 넣어 버무려요.")}));

        recipes.add(recipe("r2", "연어 아보카도 볼", "🥗", 15, 1, "쉬움",
                new Recipe.Ingredient[]{ing("연어 필렛", "150g"), ing("아보카도", "1개"), ing("밥", "1공기"),
                        ing("간장 소스", "2큰술"), ing("김가루", "")},
                new Recipe.Step[]{step("재료 준비", 5, "연어와 아보카도를 한입 크기로 썰어요."),
                        step("올리기", 5, "밥 위에 연어와 아보카도를 올리고 소스를 뿌려요.")}));

        recipes.add(recipe("r3", "블루베리 요거트 스무디", "🥤", 5, 1, "쉬움",
                new Recipe.Ingredient[]{ing("냉동 블루베리", "100g"), ing("그릭 요거트", "100g"), ing("우유", "150ml"),
                        ing("얼음", "4개"), ing("꿀", "1큰술")},
                new Recipe.Step[]{step("갈기", 3, "모든 재료를 믹서에 넣고 곱게 갈아요.")}));

        recipes.add(recipe("r4", "토스카나식 마늘 치킨", "🍗", 25, 2, "보통",
                new Recipe.Ingredient[]{ing("닭가슴살", "2개"), ing("마늘", "5쪽"), ing("크림", "100ml"),
                        ing("시금치", "50g"), ing("건토마토", "30g"), ing("파르메산", "10g")},
                new Recipe.Step[]{step("재료 손질하기", 5, "닭가슴살에 소금·후추를 뿌려요. 마늘은 편 썰고, 채소는 씻어 준비해요."),
                        step("닭가슴살 굽기", 10, "팬에 올리브유 1큰술을 두르고 닭가슴살 양면을 노릇하게 구워 덜어요."),
                        step("크림 소스에 끓이기", 10, "마늘·건토마토를 볶고 크림을 넣어요. 닭·시금치를 넣어 닭 중심 75℃에서 1분.")}));
    }

    private static String uid() {
        return UUID.randomUUID().toString();
    }

    private static Recipe.Ingredient ing(String foodName, String amount) {
        return new Recipe.Ingredient(foodName, amount);
    }

    private static Recipe.Step step(String title, int minutes, String desc) {
        return new Recipe.Step(title, minutes, desc);
    }

    private static Recipe recipe(String id, String name, String emoji, int minutes, int servings, String difficulty,
                                 Recipe.Ingredient[] ingredients, Recipe.Step[] steps) {
        Recipe r = new Recipe();
        r.id = id;
        r.name = name;
        r.emoji = emoji;
        r.minutes = minutes;
        r.servings = servings;
        r.difficulty = difficulty;
        r.ingredients = new ArrayList<>(Arrays.asList(ingredients));
        r.steps = new ArrayList<>(Arrays.asList(steps));
        return r;
    }
}
