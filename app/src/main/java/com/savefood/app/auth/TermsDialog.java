package com.savefood.app.auth;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.annotation.RawRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.savefood.app.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** 이용약관·개인정보 처리방침 전문 보기 (res/raw 텍스트) */
public final class TermsDialog {

    private TermsDialog() {}

    public static void showService(Context context, @Nullable Runnable onAgree) {
        show(context, "서비스 이용약관", R.raw.terms_service, onAgree);
    }

    public static void showPrivacy(Context context, @Nullable Runnable onAgree) {
        show(context, "개인정보 처리방침", R.raw.privacy_policy, onAgree);
    }

    /** onAgree가 있으면 [동의] 버튼을 함께 표시 */
    private static void show(Context context, String title, @RawRes int res, @Nullable Runnable onAgree) {
        String body = read(context, res)
                .replace("{CONTACT}", context.getString(R.string.privacy_contact));
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setMessage(body);
        if (onAgree != null) {
            builder.setNegativeButton("닫기", null)
                    .setPositiveButton("동의", (d, w) -> onAgree.run());
        } else {
            builder.setPositiveButton("닫기", null);
        }
        builder.show();
    }

    private static String read(Context context, @RawRes int res) {
        try (InputStream in = context.getResources().openRawResource(res);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
            return sb.toString().trim();
        } catch (IOException e) {
            return "내용을 불러오지 못했어요.";
        }
    }
}
