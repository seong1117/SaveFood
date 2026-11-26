package com.savefood.app.data;

import android.text.Html;
import android.util.Log;

import androidx.annotation.Nullable;

import com.savefood.app.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * 유튜브 레시피 영상 검색 (YouTube Data API v3, search.list).
 * AI 는 실제 영상 주소를 모르므로(지어낼 수 있음) 검색 API 로 진짜 영상을 찾는다.
 * 키는 local.properties 의 YOUTUBE_API_KEY (커밋 금지). 키가 없으면 검색 링크만 쓴다.
 * 네트워크를 쓰므로 백그라운드 스레드에서만 호출할 것.
 */
public final class YoutubeClient {
    private YoutubeClient() { }

    private static final String TAG = "YoutubeClient";
    private static final String ENDPOINT = "https://www.googleapis.com/youtube/v3/search";

    public static final class Video {
        public final String id;
        public final String title;

        Video(String id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    public static boolean isAvailable() {
        return !BuildConfig.YOUTUBE_API_KEY.trim().isEmpty();
    }

    /** 앱 안에서 재생 가능한 영상 1개. 키가 없거나 실패하면 null (레시피 저장은 계속 진행) */
    @Nullable
    public static Video search(String query) {
        if (!isAvailable() || query == null || query.trim().isEmpty()) return null;
        HttpURLConnection conn = null;
        try {
            String url = ENDPOINT + "?part=snippet&type=video&maxResults=1&videoEmbeddable=true"
                    + "&relevanceLanguage=ko&regionCode=KR&safeSearch=strict"
                    + "&q=" + URLEncoder.encode(query.trim(), "UTF-8")
                    + "&key=" + URLEncoder.encode(BuildConfig.YOUTUBE_API_KEY.trim(), "UTF-8");
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(15_000);
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "HTTP " + code + ": " + readAll(conn.getErrorStream()));
                return null;
            }
            JSONArray items = new JSONObject(readAll(conn.getInputStream())).optJSONArray("items");
            if (items == null || items.length() == 0) return null;
            JSONObject item = items.getJSONObject(0);
            String id = item.getJSONObject("id").optString("videoId", "");
            if (id.isEmpty()) return null;
            String title = item.getJSONObject("snippet").optString("title", "");
            // 제목에 &quot; 같은 HTML 엔티티가 섞여 옴
            title = Html.fromHtml(title, Html.FROM_HTML_MODE_LEGACY).toString();
            return new Video(id, title);
        } catch (Exception e) {
            Log.w(TAG, "영상 검색 실패", e);
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        if (in == null) return "";
        try (InputStream is = in) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = is.read(chunk)) != -1) buf.write(chunk, 0, n);
            return buf.toString("UTF-8");
        }
    }
}
