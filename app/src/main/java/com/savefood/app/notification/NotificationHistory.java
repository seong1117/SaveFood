package com.savefood.app.notification;

import android.util.Log;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 보낸 유통기한 알림 기록.
 * Firestore users/{uid}/notifications 에 저장 → 홈 화면 종 아이콘에서 조회.
 */
public final class NotificationHistory {

    private static final String TAG = "NotificationHistory";
    private static final String F_TITLE = "title";
    private static final String F_LINES = "lines";
    private static final String F_SENT_AT = "sentAt";

    /** 알림 1건 */
    public static class Entry {
        public final String title;
        public final List<String> lines;
        public final Date sentAt;

        Entry(String title, List<String> lines, Date sentAt) {
            this.title = title;
            this.lines = lines;
            this.sentAt = sentAt;
        }
    }

    public interface Callback {
        void onLoaded(List<Entry> entries);
        void onError(Exception e);
    }

    private NotificationHistory() {}

    private static CollectionReference col(String uid) {
        return FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("notifications");
    }

    /** 알림 기록 저장. Worker(백그라운드 스레드)에서 호출 */
    public static void saveBlocking(String title, List<String> lines) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        Map<String, Object> data = new HashMap<>();
        data.put(F_TITLE, title);
        data.put(F_LINES, lines);
        data.put(F_SENT_AT, Timestamp.now());
        try {
            Tasks.await(col(user.getUid()).add(data), 10, TimeUnit.SECONDS);
        } catch (Exception e) {
            // 오프라인이면 기기에 먼저 저장되고, 다음에 연결될 때 서버에 올라감
            Log.w(TAG, "알림 기록 서버 저장 지연", e);
        }
    }

    /** 최근 알림 기록을 최신순으로 불러옴 (메인 스레드에서 결과 전달) */
    public static void loadRecent(int limit, Callback cb) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { cb.onLoaded(new ArrayList<>()); return; }

        col(user.getUid())
                .orderBy(F_SENT_AT, Query.Direction.DESCENDING)
                .limit(limit)
                .get()
                .addOnSuccessListener(snap -> {
                    List<Entry> list = new ArrayList<>();
                    for (DocumentSnapshot d : snap.getDocuments()) {
                        Timestamp ts = d.getTimestamp(F_SENT_AT);
                        Object raw = d.get(F_LINES);
                        List<String> lines = new ArrayList<>();
                        if (raw instanceof List) {
                            for (Object o : (List<?>) raw) lines.add(String.valueOf(o));
                        }
                        list.add(new Entry(d.getString(F_TITLE), lines,
                                ts == null ? new Date() : ts.toDate()));
                    }
                    cb.onLoaded(list);
                })
                .addOnFailureListener(cb::onError);
    }
}