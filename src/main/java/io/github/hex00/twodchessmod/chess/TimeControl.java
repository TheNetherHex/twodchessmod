package io.github.hex00.twodchessmod.chess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public enum TimeControl {
    UNLIMITED("unlimited", TimeCategory.NONE, "time.twodchessmod.unlimited", 0, 0),

    BULLET_1_0("1+0", TimeCategory.BULLET, "time.twodchessmod.bullet_1_0", 60, 0),
    BULLET_1_1("1+1", TimeCategory.BULLET, "time.twodchessmod.bullet_1_1", 60, 1),
    BULLET_2_1("2+1", TimeCategory.BULLET, "time.twodchessmod.bullet_2_1", 120, 1),
    BULLET_30S("30s", TimeCategory.BULLET, "time.twodchessmod.bullet_30s", 30, 0),
    BULLET_20_1("20s+1", TimeCategory.BULLET, "time.twodchessmod.bullet_20_1", 20, 1),

    BLITZ_3_0("3+0", TimeCategory.BLITZ, "time.twodchessmod.blitz_3_0", 180, 0),
    BLITZ_3_2("3+2", TimeCategory.BLITZ, "time.twodchessmod.blitz_3_2", 180, 2),
    BLITZ_5_0("5+0", TimeCategory.BLITZ, "time.twodchessmod.blitz_5_0", 300, 0),
    BLITZ_5_3("5+3", TimeCategory.BLITZ, "time.twodchessmod.blitz_5_3", 300, 3),

    RAPID_10_0("10+0", TimeCategory.RAPID, "time.twodchessmod.rapid_10_0", 600, 0),
    RAPID_10_5("10+5", TimeCategory.RAPID, "time.twodchessmod.rapid_10_5", 600, 5),
    RAPID_15_10("15+10", TimeCategory.RAPID, "time.twodchessmod.rapid_15_10", 900, 10),
    RAPID_20_0("20+0", TimeCategory.RAPID, "time.twodchessmod.rapid_20_0", 1200, 0),
    RAPID_30_0("30+0", TimeCategory.RAPID, "time.twodchessmod.rapid_30_0", 1800, 0),
    RAPID_60_0("60+0", TimeCategory.RAPID, "time.twodchessmod.rapid_60_0", 3600, 0);

    public enum TimeCategory {
        NONE("time.category.twodchessmod.none"),
        BULLET("time.category.twodchessmod.bullet"),
        BLITZ("time.category.twodchessmod.blitz"),
        RAPID("time.category.twodchessmod.rapid");

        private final String translationKey;

        TimeCategory(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }
    }

    private static final Map<TimeCategory, List<TimeControl>> BY_CATEGORY = new EnumMap<>(TimeCategory.class);

    static {
        for (TimeCategory cat : TimeCategory.values()) {
            BY_CATEGORY.put(cat, new ArrayList<>());
        }
        for (TimeControl tc : values()) {
            BY_CATEGORY.get(tc.category).add(tc);
        }
        for (TimeCategory cat : TimeCategory.values()) {
            BY_CATEGORY.put(cat, Collections.unmodifiableList(BY_CATEGORY.get(cat)));
        }
    }

    private final String id;
    private final TimeCategory category;
    private final String translationKey;
    private final int baseSeconds;
    private final int incrementSeconds;

    TimeControl(String id, TimeCategory category, String translationKey, int baseSeconds, int incrementSeconds) {
        this.id = id;
        this.category = category;
        this.translationKey = translationKey;
        this.baseSeconds = baseSeconds;
        this.incrementSeconds = incrementSeconds;
    }

    public String getId() {
        return id;
    }

    public TimeCategory getCategory() {
        return category;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public int getBaseSeconds() {
        return baseSeconds;
    }

    public int getIncrementSeconds() {
        return incrementSeconds;
    }

    public long getInitialTimeMs() {
        return baseSeconds * 1000L;
    }

    public long getIncrementMs() {
        return incrementSeconds * 1000L;
    }

    public boolean isTimed() {
        return baseSeconds > 0;
    }

    public String toPgnTagValue() {
        return isTimed() ? (baseSeconds + "+" + incrementSeconds) : "-";
    }

    public static List<TimeControl> byCategory(TimeCategory category) {
        return BY_CATEGORY.getOrDefault(category, List.of());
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
        for (TimeControl tc : values()) {
            if (tc.isTimed() && (tc.baseSeconds + "+" + tc.incrementSeconds).equals(norm)) {
                return tc;
            }
        }
        return switch (norm) {
            case "none", "-", "0" -> UNLIMITED;
            case "bullet", "1" -> BULLET_1_0;
            case "2" -> BULLET_2_1;
            case "30sec", "0.5+0", "0:30" -> BULLET_30S;
            case "20s", "20+1" -> BULLET_20_1;
            case "3" -> BLITZ_3_0;
            case "blitz" -> BLITZ_3_2;
            case "5" -> BLITZ_5_0;
            case "rapid", "10" -> RAPID_10_0;
            case "15" -> RAPID_15_10;
            case "20", "20m" -> RAPID_20_0;
            case "30", "30m" -> RAPID_30_0;
            case "60", "60m" -> RAPID_60_0;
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