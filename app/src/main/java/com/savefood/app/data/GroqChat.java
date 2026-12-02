package com.savefood.app.data;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.savefood.app.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Groq 채팅 API 공통 호출부 (레시피 AI·스캔 AI가 같이 씀).
 * JSON 응답만 받고, 무료 한도(429)는 한 번 기다렸다 다시 시도한다.
 * 키는 local.properties 의 GROQ_API_KEY (커밋 금지).
 */
public final class GroqChat {

    private static final String TAG = "GroqChat";
    private static final String ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
    // 무료 모델 목록은 Groq 콘솔에서 확인 후 필요하면 변경
    public static final String MODEL = "openai/gpt-oss-120b";

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private GroqChat() { }

    /** 키가 없으면 AI 기능을 숨김 */
    public static boolean isAvailable() {
        return !BuildConfig.GROQ_API_KEY.trim().isEmpty();
    }

    // ---------- 공통 실행 (백그라운드 → 메인 스레드) ----------
    public interface Work<T> {
        T run() throws IOException, JSONException, AiException;
    }

    /** 백그라운드에서 실행하고, 결과나 사용자용 오류 문구를 메인 스레드로 넘긴다. */
    public static <T> void runAsync(Work<T> work, Consumer<T> onSuccess, Consumer<String> onError) {
        EXECUTOR.execute(() -> {
            String error;
            try {
                T result = work.run();
                MAIN.post(() -> onSuccess.accept(result));
                return;
            } catch (AiException e) {
                error = e.getMessage();
            } catch (IOException e) {
                Log.w(TAG, "network", e);
                error = "인터넷 연결을 확인해 주세요.";
            } catch (JSONException e) {
                Log.w(TAG, "json", e);
                error = "AI 응답을 읽지 못했어요. 다시 시도해 주세요.";
            }
            String message = error;
            MAIN.post(() -> onError.accept(message));
        });
    }

    // ---------- 요청 ----------
    /** 시스템·사용자 메시지를 보내고 응답 본문(JSON 문자열)을 돌려준다. 백그라운드 스레드에서 호출. */
    public static String chat(String systemPrompt, String userContent, double temperature)
            throws IOException, JSONException, AiException {
        try {
            return chatOnce(systemPrompt, userContent, temperature);
        } catch (RateLimitException e) {
            // 무료 한도(분당 요청·토큰) 초과: 잠깐 기다렸다가 한 번만 다시 시도
            try {
                Thread.sleep(e.waitMillis);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new AiException(e.getMessage());
            }
            try {
                return chatOnce(systemPrompt, userContent, temperature);
            } catch (RateLimitException again) {
                throw new AiException(again.getMessage());
            }
        }
    }

    private static String chatOnce(String systemPrompt, String userContent, double temperature)
            throws IOException, JSONException, AiException, RateLimitException {
        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("temperature", temperature)
                .put("response_format", new JSONObject().put("type", "json_object"))
                .put("messages", new JSONArray()
                        .put(new JSONObject().put("role", "system").put("content", systemPrompt))
                        .put(new JSONObject().put("role", "user").put("content", userContent)));

        HttpURLConnection conn = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(30_000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setRequestProperty("Authorization", "Bearer " + BuildConfig.GROQ_API_KEY.trim());
            try (OutputStream out = conn.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                Log.w(TAG, "HTTP " + code + ": " + readAll(conn.getErrorStream()));
                if (code == 401) throw new AiException("AI 키가 올바르지 않아요. local.properties 를 확인해 주세요.");
                if (code == 429) throw new RateLimitException(retryAfterMillis(conn));
                throw new AiException("AI 서버 오류가 발생했어요. (" + code + ")");
            }
            JSONObject res = new JSONObject(readAll(conn.getInputStream()));
            return res.getJSONArray("choices").getJSONObject(0)
                    .getJSONObject("message").getString("content");
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream is = in) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = is.read(chunk)) != -1) buf.write(chunk, 0, n);
            return buf.toString("UTF-8");
        }
    }

    // Retry-After(초) 헤더를 따르되 1~20초 사이로 제한
    private static long retryAfterMillis(HttpURLConnection conn) {
        long seconds = 10;
        try {
            String header = conn.getHeaderField("Retry-After");
            if (header != null) seconds = (long) Math.ceil(Double.parseDouble(header.trim()));
        } catch (NumberFormatException ignored) { }
        return Math.max(1, Math.min(20, seconds)) * 1000L;
    }

    // ---------- 응답 도우미 ----------
    /** 응답에 앞뒤 문장이 섞여도 { ... } 부분만 꺼낸다. */
    public static String extractJson(String content) throws JSONException {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start < 0 || end <= start) throw new JSONException("JSON 없음");
        return content.substring(start, end + 1);
    }

    /** null 값이면 "null" 문자열 대신 빈 문자열 */
    public static String str(JSONObject o, String key) {
        return o.isNull(key) ? "" : o.optString(key, "").trim();
    }

    /** 사용자에게 그대로 보여 줄 오류 */
    public static class AiException extends Exception {
        public AiException(String message) { super(message); }
    }

    private static class RateLimitException extends Exception {
        final long waitMillis;
        RateLimitException(long waitMillis) {
            super("AI 요청이 많아요. 잠시 후 다시 시도해 주세요.");
            this.waitMillis = waitMillis;
        }
    }
}
