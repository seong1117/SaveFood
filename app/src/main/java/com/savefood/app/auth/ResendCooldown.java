package com.savefood.app.auth;

/**
 * 인증 메일 재발송 대기 시간(연타 방지). 안드로이드에 의존하지 않는 순수 자바라 단위 테스트가 쉽다.
 * 마지막으로 보낸 시각을 앱이 켜져 있는 동안 기억하므로, 화면이 다시 만들어져도 대기가 이어진다.
 * (Firebase 도 짧은 시간에 많이 보내면 막으므로, 앱에서도 먼저 간격을 둔다.)
 */
final class ResendCooldown {
    private ResendCooldown() { }

    static final long COOLDOWN_MS = 60_000L;

    private static long lastSentAt = 0L;

    /** 인증 메일을 보냈을 때 호출 (회원가입 직후 포함) */
    static synchronized void markSent() {
        lastSentAt = System.currentTimeMillis();
    }

    /** 지금 남은 대기 시간(ms). 0 이면 보낼 수 있다. */
    static synchronized long remainingMs() {
        return remainingMs(lastSentAt, System.currentTimeMillis(), COOLDOWN_MS);
    }

    // ---------------- 순수 계산 (테스트 대상) ----------------

    /** 보낸 적이 없거나 대기가 끝났으면 0. 시계가 거꾸로 가도 대기 시간을 넘지 않는다. */
    static long remainingMs(long lastSentAt, long now, long cooldownMs) {
        if (lastSentAt <= 0) return 0;
        long left = cooldownMs - (now - lastSentAt);
        return Math.max(0, Math.min(cooldownMs, left));
    }

    /** 남은 시간을 올림해서 초로 표시 (0.1초 남아도 1초) */
    static int secondsCeil(long ms) {
        return ms <= 0 ? 0 : (int) ((ms + 999) / 1000);
    }

    static String label(int seconds) {
        return seconds > 0 ? "다시 보내기 (" + seconds + "초)" : "인증 메일 다시 보내기";
    }
}
