package com.savefood.app.data;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseUser;
import com.savefood.app.auth.AuthHelper;

import java.util.List;

/**
 * 온보딩에서 고른 사용자 취향: "자주 먹는 식품"과 "자주 해 먹는 요리 유형".
 *
 * - 기기(SharedPreferences)에 계정별로 저장해 화면에서 바로 읽고,
 * - 로그인한 계정이면 Firestore(users/{uid})에도 저장해 다른 기기에서 로그인해도 이어진다.
 * - 게스트는 "guest" 칸에 기기에만 저장한다.
 *
 * 쓰는 곳: 스캔 화면 빠른 선택 칩(favoriteFoods), 레시피 추가 화면 추천 요리(recipeTypes).
 */
public final class UserPrefs {

    private static final String FILE = "savefood_user_prefs";
    private static final String GUEST = "guest";

    private static UserPrefs instance;

    public static synchronized UserPrefs get(@NonNull Context context) {
        if (instance == null) instance = new UserPrefs(context.getApplicationContext());
        return instance;
    }

    private final Context app;
    private final SharedPreferences sp;

    private UserPrefs(Context app) {
        this.app = app;
        this.sp = app.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** 로그인한 계정의 uid, 게스트·Firebase 미설정이면 null */
    private String accountUid() {
        FirebaseUser user = AuthHelper.currentUser(app);
        return user == null ? null : user.getUid();
    }

    private String owner() {
        String uid = accountUid();
        return uid == null ? GUEST : uid;
    }

    /** 온보딩을 마쳤는지(건너뛰어도 true) */
    public boolean isOnboarded() {
        return sp.getBoolean("onboarded_" + owner(), false);
    }

    @NonNull
    public List<String> favoriteFoods() {
        return PrefCodec.decode(sp.getString("foods_" + owner(), ""));
    }

    /** RecipeTypes 의 id 목록 */
    @NonNull
    public List<String> recipeTypes() {
        return PrefCodec.decode(sp.getString("types_" + owner(), ""));
    }

    /** 온보딩 결과 저장. 선택이 비어 있어도 "온보딩 완료"로 기록한다. */
    public void save(@NonNull List<String> foods, @NonNull List<String> recipeTypes) {
        saveLocal(owner(), foods, recipeTypes);
        String uid = accountUid();
        if (uid != null) UserRepository.get().savePreferences(uid, foods, recipeTypes);
    }

    /**
     * 서버에 저장된 취향을 기기로 가져온다 (새 기기에서 로그인했을 때).
     * 서버에 온보딩 기록이 없으면 기기 값을 건드리지 않는다.
     */
    public void syncFromServer() {
        String uid = accountUid();
        if (uid == null) return;
        UserRepository.get().loadPreferences(uid, (onboarded, foods, types) -> {
            if (onboarded) saveLocal(uid, foods, types);
        });
    }

    private void saveLocal(String owner, List<String> foods, List<String> types) {
        sp.edit()
                .putBoolean("onboarded_" + owner, true)
                .putString("foods_" + owner, PrefCodec.encode(foods))
                .putString("types_" + owner, PrefCodec.encode(types))
                .apply();
    }
}
