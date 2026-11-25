package com.savefood.app.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.savefood.app.R;
import com.savefood.app.notification.NotificationHistory;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

/** 홈 화면 종 아이콘: 지금까지 받은 유통기한 알림 목록 */
public class NotificationHistorySheet extends BottomSheetDialogFragment {

    private static final int MAX_ITEMS = 30;   // 최근 30개까지 표시

    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("M월 d일 (E) HH:mm", Locale.KOREAN);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_notification_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        LinearLayout list = v.findViewById(R.id.list_notifications);
        TextView tvEmpty = v.findViewById(R.id.tv_empty);

        tvEmpty.setText("불러오는 중...");
        tvEmpty.setVisibility(View.VISIBLE);

        NotificationHistory.loadRecent(MAX_ITEMS, new NotificationHistory.Callback() {
            @Override
            public void onLoaded(List<NotificationHistory.Entry> entries) {
                if (!isAdded()) return;
                list.removeAllViews();
                if (entries.isEmpty()) {
                    tvEmpty.setText("아직 받은 알림이 없어요.");
                    return;
                }
                tvEmpty.setVisibility(View.GONE);

                LayoutInflater inflater = LayoutInflater.from(requireContext());
                for (NotificationHistory.Entry e : entries) {
                    View item = inflater.inflate(R.layout.item_notification_history, list, false);
                    ((TextView) item.findViewById(R.id.tv_time)).setText(timeFormat.format(e.sentAt));
                    ((TextView) item.findViewById(R.id.tv_title)).setText(e.title);
                    ((TextView) item.findViewById(R.id.tv_lines)).setText(String.join("\n", e.lines));
                    list.addView(item);
                }
            }

            @Override
            public void onError(Exception e) {
                if (!isAdded()) return;
                tvEmpty.setText("알림 기록을 불러오지 못했어요.");
            }
        });
    }
}