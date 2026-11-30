package com.savefood.app.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.savefood.app.notification.DailyExpiryScheduler;
import com.savefood.app.notification.NotificationSettings;

import com.google.firebase.auth.FirebaseUser;
import com.savefood.app.BuildConfig;
import com.savefood.app.R;
import com.savefood.app.auth.TermsDialog;
import com.savefood.app.auth.AuthHelper;
import com.savefood.app.ui.onboarding.OnboardingActivity;
import com.savefood.app.util.PermissionNotice;

/** 설정: 계정 요약 + 계정 관리 화면 진입. */
public class SettingsFragment extends Fragment {

    private TextView tvAccount;
    private TextView tvEmail;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tvAccount = view.findViewById(R.id.tv_account);
        tvEmail = view.findViewById(R.id.tv_email);
        ((TextView) view.findViewById(R.id.tv_version)).setText("버전 " + BuildConfig.VERSION_NAME);

        view.findViewById(R.id.btn_account).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AccountActivity.class)));

        // 앱 소개 처음부터 / 자주 먹는 식품·요리 유형만 다시 고르기
        view.findViewById(R.id.btn_guide).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), OnboardingActivity.class)));
        view.findViewById(R.id.btn_prefs).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), OnboardingActivity.class)
                        .putExtra(OnboardingActivity.EXTRA_START_PAGE, OnboardingActivity.START_PREFERENCES)));

        // 유통기한 알림 시간 설정
        TextView tvNotifyTime = view.findViewById(R.id.tv_notify_time);
        tvNotifyTime.setText(NotificationSettings.formatTime(
                NotificationSettings.getHour(requireContext()),
                NotificationSettings.getMinute(requireContext())));

        view.findViewById(R.id.row_notify_time).setOnClickListener(v -> {
            MaterialTimePicker picker = new MaterialTimePicker.Builder()
                    .setTimeFormat(TimeFormat.CLOCK_12H)
                    .setHour(NotificationSettings.getHour(requireContext()))
                    .setMinute(NotificationSettings.getMinute(requireContext()))
                    .setTitleText("알림 받을 시간")
                    .build();
            picker.addOnPositiveButtonClickListener(x -> {
                NotificationSettings.setTime(requireContext(), picker.getHour(), picker.getMinute());
                DailyExpiryScheduler.scheduleNext(requireContext());   // 새 시각으로 다시 예약
                tvNotifyTime.setText(NotificationSettings.formatTime(picker.getHour(), picker.getMinute()));
            });
            picker.show(getChildFragmentManager(), "notify_time");
        });

        view.findViewById(R.id.btn_terms).setOnClickListener(v ->
                TermsDialog.showService(requireContext(), null));
        view.findViewById(R.id.btn_privacy).setOnClickListener(v ->
                TermsDialog.showPrivacy(requireContext(), null));
        view.findViewById(R.id.btn_permissions).setOnClickListener(v ->
                PermissionNotice.show(requireContext()));
    }

    @Override
    public void onResume() {
        super.onResume();
        bind();   // 계정 화면에서 닉네임을 바꾸고 돌아왔을 때 반영
    }

    private void bind() {
        FirebaseUser user = AuthHelper.currentUser(requireContext());
        if (user == null) {
            tvAccount.setText("게스트");
            tvEmail.setText("로그인하면 데이터가 계정에 저장돼요");
            return;
        }
        String nickname = user.getDisplayName();
        tvAccount.setText(nickname != null && !nickname.trim().isEmpty() ? nickname : "닉네임 미설정");
        tvEmail.setText(user.getEmail());
    }
}
