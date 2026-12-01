package com.savefood.app.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * 앱 접근권한 안내 (정보통신망법 제22조의2, 방송통신위원회 앱 접근권한 가이드).
 * 처음 한 번은 권한을 묻기 전에 보여 주고, 설정 화면에서 언제든 다시 볼 수 있다.
 */
public final class PermissionNotice {

    private static final String PREFS = "permission_notice";
    private static final String KEY_SEEN = "seen";

    private static final String TITLE = "앱 접근권한 안내";
    private static final String TEXT =
            "세이브 푸드는 아래 기능을 위해 접근권한을 사용해요.\n\n"
            + "[필수 접근권한]\n없음\n\n"
            + "[선택 접근권한]\n"
            + "• 카메라: 식재료·가격표·영수증·소비기한 촬영\n"
            + "• 알림: 소비기한 임박 알림\n\n"
            + "선택 접근권한은 필요할 때 허용 여부를 따로 물어요. 허용하지 않아도 다른 기능은 이용할 수 있고, "
            + "카메라 대신 사진 불러오기나 직접 입력으로 식재료를 등록할 수 있어요.\n\n"
            + "권한은 휴대폰의 [설정 > 애플리케이션 > 세이브 푸드 > 권한]에서 언제든 바꿀 수 있어요.";

    private PermissionNotice() { }

    /** 아직 안내를 확인하지 않았으면 안내를 띄우고, 확인한 뒤에 then 을 실행한다. */
    public static void showIfNeeded(@NonNull Context context, @NonNull Runnable then) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_SEEN, false)) {
            then.run();
            return;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(TITLE)
                .setMessage(TEXT)
                .setCancelable(false)
                .setPositiveButton("확인", (d, w) -> {
                    prefs.edit().putBoolean(KEY_SEEN, true).apply();
                    then.run();
                })
                .show();
    }

    /** 설정 화면에서 다시 보기 */
    public static void show(@NonNull Context context) {
        new MaterialAlertDialogBuilder(context)
                .setTitle(TITLE)
                .setMessage(TEXT)
                .setPositiveButton("닫기", null)
                .show();
    }
}
