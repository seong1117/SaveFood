package com.savefood.app.auth;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.savefood.app.R;

/**
 * 이메일 인증(verifyEmail) 또는 비밀번호 재설정(resetPassword) 링크를 눌렀을 때
 * 앱 내에서 깔끔하게 처리하는 커스텀 액션 화면.
 */
public class AuthActionActivity extends AppCompatActivity {

    private TextView tvTitle, tvDesc;
    private View layoutResetPassword;
    private TextInputEditText etNewPassword, etConfirmPassword;
    private MaterialButton btnSubmit;
    private LinearProgressIndicator progress;

    private String mode;
    private String oobCode;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_auth_action);

        tvTitle = findViewById(R.id.tv_action_title);
        tvDesc = findViewById(R.id.tv_action_desc);
        layoutResetPassword = findViewById(R.id.layout_reset_password);
        etNewPassword = findViewById(R.id.et_new_password);
        etConfirmPassword = findViewById(R.id.et_confirm_password);
        btnSubmit = findViewById(R.id.btn_action_submit);
        progress = findViewById(R.id.progress);

        Intent intent = getIntent();
        Uri data = intent.getData();
        if (data != null) {
            mode = data.getQueryParameter("mode");
            oobCode = data.getQueryParameter("oobCode");
        }

        if (mode == null) {
            mode = intent.getStringExtra("mode");
            oobCode = intent.getStringExtra("oobCode");
        }

        if ("verifyEmail".equals(mode)) {
            setupVerifyEmail();
        } else if ("resetPassword".equals(mode)) {
            setupResetPassword();
        } else {
            tvTitle.setText("유효하지 않은 링크");
            tvDesc.setText("요청하신 링크가 올바르지 않거나 만료되었습니다.");
            btnSubmit.setText("로그인 화면으로");
            btnSubmit.setOnClickListener(v -> AuthHelper.openLogin(this));
        }
    }

    private void setupVerifyEmail() {
        tvTitle.setText("이메일 인증 중...");
        tvDesc.setText("잠시만 기다려 주세요. 이메일 인증을 처리하고 있어요.");
        layoutResetPassword.setVisibility(View.GONE);
        btnSubmit.setVisibility(View.GONE);
        setLoading(true);

        if (oobCode == null) {
            setLoading(false);
            tvTitle.setText("인증 코드 오류");
            tvDesc.setText("인증 코드를 찾을 수 없습니다.");
            btnSubmit.setVisibility(View.VISIBLE);
            btnSubmit.setText("로그인 화면으로");
            btnSubmit.setOnClickListener(v -> AuthHelper.openLogin(this));
            return;
        }

        FirebaseAuth.getInstance().applyActionCode(oobCode)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    btnSubmit.setVisibility(View.VISIBLE);
                    if (task.isSuccessful()) {
                        tvTitle.setText("🎉 이메일 인증 완료!");
                        tvDesc.setText("이메일 인증이 성공적으로 완료되었습니다. 이제 세이브 푸드를 이용하실 수 있어요!");
                        btnSubmit.setText("로그인하러 가기");
                        btnSubmit.setOnClickListener(v -> AuthHelper.openLogin(this));
                    } else {
                        tvTitle.setText("인증 실패");
                        tvDesc.setText(AuthErrors.message(task.getException()));
                        btnSubmit.setText("로그인 화면으로");
                        btnSubmit.setOnClickListener(v -> AuthHelper.openLogin(this));
                    }
                });
    }

    private void setupResetPassword() {
        tvTitle.setText("비밀번호 재설정");
        tvDesc.setText("새로 사용할 비밀번호를 입력해 주세요.");
        layoutResetPassword.setVisibility(View.VISIBLE);
        btnSubmit.setText("비밀번호 변경하기");
        btnSubmit.setOnClickListener(v -> confirmResetPassword());
    }

    private void confirmResetPassword() {
        String newPw = etNewPassword.getText() == null ? "" : etNewPassword.getText().toString();
        String confirm = etConfirmPassword.getText() == null ? "" : etConfirmPassword.getText().toString();

        String error = AuthValidator.password(newPw);
        if (error != null) {
            etNewPassword.setError(error);
            return;
        }
        if (!newPw.equals(confirm)) {
            etConfirmPassword.setError("비밀번호가 일치하지 않아요");
            return;
        }
        if (oobCode == null) {
            Toast.makeText(this, "재설정 코드가 유효하지 않습니다.", Toast.LENGTH_LONG).show();
            return;
        }

        setLoading(true);
        FirebaseAuth.getInstance().confirmPasswordReset(oobCode, newPw)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        Toast.makeText(this, "비밀번호가 성공적으로 변경되었습니다. 새 비밀번호로 로그인해 주세요.", Toast.LENGTH_LONG).show();
                        AuthHelper.openLogin(this);
                    } else {
                        Toast.makeText(this, AuthErrors.message(task.getException()), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
        btnSubmit.setEnabled(!loading);
    }
}
