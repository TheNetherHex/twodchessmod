package io.github.hex00.twodchessmod.chess;

import java.util.Locale;

public enum TimeControl {
    UNLIMITED("unlimited", "time.twodchessmod.unlimited", 0L, 0L),
    BULLET_1_0("1+0", "time.twodchessmod.bullet_1_0", 60_000L, 0L),
    BLITZ_3_2("3+2", "time.twodchessmod.blitz_3_2", 180_000L, 2_000L),
    BLITZ_5_0("5+0", "time.twodchessmod.blitz_5_0", 300_000L, 0L),
    RAPID_10_0("10+0", "time.twodchessmod.rapid_10_0", 600_000L, 0L);

    private final String id;
    private final String translationKey;
    private final long initialTimeMs;
    private final long incrementMs;

    TimeControl(String id, String translationKey, long initialTimeMs, long incrementMs) {
        this.id = id;
        this.translationKey = translationKey;
        this.initialTimeMs = initialTimeMs;
        this.incrementMs = incrementMs;
    }

    public String getId() {
        return id;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public long getInitialTimeMs() {
        return initialTimeMs;
    }

    public long getIncrementMs() {
        return incrementMs;
    }

    public boolean isTimed() {
        return initialTimeMs > 0L;
    }

    public static TimeControl fromId(String raw) {
        if (raw == null || raw.isBlank()) {
            return UNLIMITED;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        for (TimeControl tc : values()) {
            if (tc.id.equals(norm) || tc.name().toLowerCase(Locale.ROOT).equals(norm)) {
                return tc;
            }
        }
        return switch (norm) {
            case "bullet", "1" -> BULLET_1_0;
            case "blitz", "3+2" -> BLITZ_3_2;
            case "5", "5+0" -> BLITZ_5_0;
            case "rapid", "10", "10+0" -> RAPID_10_0;
            default -> UNLIMITED;
        };
    }

    public static String formatClock(long ms) {
        long clamped = Math.max(0L, ms);
        if (clamped < 10_000L) {
            long totalTenths = clamped / 100L;
            int secs = (int) (totalTenths / 10L);
            int tenths = (int) (totalTenths % 10L);
            return String.format(Locale.ROOT, "0:%02d.%d", secs, tenths);
        }
        long totalSeconds = (clamped + 999L) / 1000L;
        long mins = totalSeconds / 60L;
        long secs = totalSeconds % 60L;
        return String.format(Locale.ROOT, "%d:%02d", mins, secs);
    }
}