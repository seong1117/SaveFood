package com.savefood.app.auth;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.InputType;
import android.view.View;
import android.widget.ScrollView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.savefood.app.R;
import com.savefood.app.data.UserPrefs;
import com.savefood.app.ui.onboarding.OnboardingActivity;
import com.savefood.app.util.Dialogs;

/**
 * 로그인 화면 (앱 시작 화면). 회원가입은 SignUpActivity, 비밀번호 찾기는 다이얼로그로 처리.
 * 이메일 인증 전에는 로그인이 막히며, 이때 「인증 메일 다시 보내기」로 인증 메일을 다시 받을 수 있다.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputEditText etEmail;
    private TextInputEditText etPassword;
    private MaterialButton btnLogin;
    private MaterialButton btnSignUp;
    private MaterialButton btnResend;
    private LinearProgressIndicator progress;
    private ScrollView scroll;
    private View noticeCard;
    private CountDownTimer cooldownTimer;
    private boolean busy = false;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        etEmail = findViewById(R.id.et_email);
        etPassword = findViewById(R.id.et_password);
        btnLogin = findViewById(R.id.btn_login);
        btnSignUp = findViewById(R.id.btn_signup);
        progress = findViewById(R.id.progress);
        scroll = findViewById(R.id.scroll_login);
        noticeCard = findViewById(R.id.layout_verify_notice);
        btnResend = findViewById(R.id.btn_resend_verify);

        btnLogin.setOnClickListener(v -> login());
        btnSignUp.setOnClickListener(v -> startActivity(new Intent(this, SignUpActivity.class)));
        findViewById(R.id.tv_reset).setOnClickListener(v -> showResetDialog());
        btnResend.setOnClickListener(v -> resendVerification());
        findViewById(R.id.tv_resend_hint).setOnClickListener(v -> {
            showVerifyNotice();
            if (text(etEmail).isEmpty()) etEmail.requestFocus();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCooldown();   // 화면이 다시 보일 때 남은 대기 시간 이어서 표시
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (cooldownTimer != null) cooldownTimer.cancel();
    }

    @Override
    protected void onStart() {
        super.onStart();
        // 이미 로그인한 상태이고 이메일 인증도 되었으면 메인(또는 온보딩)으로
        FirebaseUser user = AuthHelper.currentUser(this);
        if (user != null) {
            if (user.isEmailVerified()) {
                if (!UserPrefs.get(this).isOnboarded()) {
                    openOnboarding();
                } else {
                    AuthHelper.openMain(this);
                }
            } else {
                FirebaseAuth.getInstance().signOut();
            }
        }
    }

    private boolean checkFirebase() {
        if (AuthHelper.isFirebaseReady(this)) return true;
        Toast.makeText(this, "Firebase 설정(google-services.json)이 필요해요.",
                Toast.LENGTH_LONG).show();
        return false;
    }

    private String text(TextInputEditText et) {
        return et.getText() == null ? "" : et.getText().toString().trim();
    }

    private void login() {
        if (!checkFirebase()) return;
        String email = text(etEmail);
        String password = passwordText();
        if (!validateInputs(email, password)) return;

        setLoading(true);
        FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    if (task.isSuccessful()) {
                        FirebaseUser user = task.getResult().getUser();
                        if (user != null && !user.isEmailVerified()) {
                            Toast.makeText(this, "이메일 인증이 완료되지 않았어요. 메일함을 확인해 주세요.", Toast.LENGTH_LONG).show();
                            FirebaseAuth.getInstance().signOut();
                            showVerifyNotice();   // 메일을 못 받았다면 여기서 다시 받을 수 있게
                        } else {
                            if (user != null && !UserPrefs.get(this).isOnboarded()) {
                                openOnboarding();
                            } else {
                                AuthHelper.openMain(this);
                            }
                        }
                    } else {
                        Toast.makeText(this, AuthErrors.message(task.getException()), Toast.LENGTH_LONG).show();
                    }
                });
    }

    private String passwordText() {
        return etPassword.getText() == null ? "" : etPassword.getText().toString();
    }

    /** 이메일 형식과 비밀번호 입력 여부 확인 (로그인·재발송 공통). 문제가 있으면 해당 칸에 오류를 표시한다. */
    private boolean validateInputs(String email, String password) {
        String error = AuthValidator.email(email);
        if (error != null) {
            etEmail.setError(error);
            return false;
        }
        if (password.isEmpty()) {
            etPassword.setError("비밀번호를 입력하세요");
            return false;
        }
        return true;
    }

    private void showVerifyNotice() {
        noticeCard.setVisibility(View.VISIBLE);
        scroll.post(() -> scroll.smoothScrollTo(0, noticeCard.getTop()));
        refreshCooldown();
    }

    /**
     * 인증 메일 다시 보내기. 로그인 전에는 사용자 정보가 없어서, 입력한 이메일·비밀번호로 잠깐 로그인해
     * 메일을 보내고 바로 로그아웃한다. (이미 인증된 계정이면 보내지 않고 로그인하라고 안내)
     */
    private void resendVerification() {
        if (!checkFirebase()) return;
        if (ResendCooldown.remainingMs() > 0) {   // 버튼이 막혀 있지만 한 번 더 확인
            refreshCooldown();
            return;
        }
        String email = text(etEmail);
        String password = passwordText();
        if (!validateInputs(email, password)) return;

        setLoading(true);
        FirebaseAuth auth = FirebaseAuth.getInstance();
        auth.signInWithEmailAndPassword(email, password).addOnCompleteListener(task -> {
            if (!task.isSuccessful()) {
                setLoading(false);
                Toast.makeText(this, AuthErrors.message(task.getException()), Toast.LENGTH_LONG).show();
                return;
            }
            FirebaseUser user = task.getResult().getUser();
            if (user == null) {
                setLoading(false);
                auth.signOut();
                return;
            }
            if (user.isEmailVerified()) {
                setLoading(false);
                auth.signOut();
                noticeCard.setVisibility(View.GONE);
                Toast.makeText(this, "이미 인증이 완료된 계정이에요. 로그인해 주세요.", Toast.LENGTH_LONG).show();
                return;
            }
            user.sendEmailVerification().addOnCompleteListener(sent -> {
                setLoading(false);
                auth.signOut();   // 인증 전에는 로그인 상태로 두지 않는다
                if (sent.isSuccessful()) {
                    ResendCooldown.markSent();
                    refreshCooldown();
                    Toast.makeText(this, "인증 메일을 다시 보냈어요. 스팸함도 확인해 주세요.", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, AuthErrors.message(sent.getException()), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /** 재발송 버튼의 문구·활성 상태를 남은 대기 시간에 맞춘다. 대기 중이면 1초마다 갱신. */
    private void refreshCooldown() {
        if (cooldownTimer != null) cooldownTimer.cancel();
        long left = ResendCooldown.remainingMs();
        updateResendButton();
        if (left > 0) {
            cooldownTimer = new CountDownTimer(left, 1000) {
                @Override
                public void onTick(long millisUntilFinished) {
                    updateResendButton();
                }

                @Override
                public void onFinish() {
                    updateResendButton();
                }
            }.start();
        }
    }

    private void updateResendButton() {
        int seconds = ResendCooldown.secondsCeil(ResendCooldown.remainingMs());
        boolean enabled = !busy && seconds == 0;
        btnResend.setText(ResendCooldown.label(seconds));
        btnResend.setEnabled(enabled);
        btnResend.setAlpha(enabled ? 1f : 0.5f);   // 고정 색상 버튼이라 비활성 상태를 흐림으로 표시
    }

    private void openOnboarding() {
        Intent intent = new Intent(this, OnboardingActivity.class);
        intent.putExtra(OnboardingActivity.EXTRA_FROM_SIGNUP, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
    }

    /** 비밀번호 찾기: 이메일 입력 → 재설정 메일 발송 */
    private void showResetDialog() {
        if (!checkFirebase()) return;
        Dialogs.input(this, "비밀번호 찾기", "가입한 이메일로 비밀번호 재설정 링크를 보내 드려요.",
                "이메일", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
                text(etEmail), "메일 보내기", email -> {
                    String error = AuthValidator.email(email);
                    if (error != null) return error;

                    FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                            .addOnCompleteListener(task -> Toast.makeText(this,
                                    task.isSuccessful()
                                            ? "가입된 이메일이라면 재설정 메일을 보냈어요. 스팸함도 확인해 보세요."
                                            : AuthErrors.message(task.getException()),
                                    Toast.LENGTH_LONG).show());
                    return null;
                });
    }

    private void setLoading(boolean loading) {
        busy = loading;
        progress.setVisibility(loading ? View.VISIBLE : View.INVISIBLE);
        btnLogin.setEnabled(!loading);
        btnSignUp.setEnabled(!loading);
        updateResendButton();
    }
}
