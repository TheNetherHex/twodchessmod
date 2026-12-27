package io.github.hex00.twodchessmod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.hex00.twodchessmod.TwoDChessMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class ChessConfig {
    public enum CoordinateMode {
        OUTSIDE("coord.twodchessmod.outside"),
        INSIDE("coord.twodchessmod.inside"),
        NONE("coord.twodchessmod.none");

        private final String translationKey;

        CoordinateMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }
    }

    public enum AnimationStyle {
        NONE("anim.twodchessmod.none", 0L),
        SMOOTH_EASE("anim.twodchessmod.smooth_ease", 140_000_000L),
        SNAPPY("anim.twodchessmod.snappy", 75_000_000L),
        BOUNCY("anim.twodchessmod.bouncy", 180_000_000L);

        private final String translationKey;
        private final long durationNanos;

        AnimationStyle(String translationKey, long durationNanos) {
            this.translationKey = translationKey;
            this.durationNanos = durationNanos;
        }

        public String getTranslationKey() {
            return translationKey;
        }

        public long getDurationNanos() {
            return durationNanos;
        }
    }

    public enum SoundPackMode {
        CHESS("sound_pack.twodchessmod.chess"),
        VANILLA("sound_pack.twodchessmod.vanilla");

        private final String translationKey;

        SoundPackMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }
    }

    public enum InvitePrivacyMode {
        NORMAL("privacy.twodchessmod.normal"),
        WHITELIST("privacy.twodchessmod.whitelist");

        private final String translationKey;

        InvitePrivacyMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return translationKey;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("twodchessmod.json");
    private static final ChessConfig INSTANCE = new ChessConfig();

    private static final class ConfigData {
        String boardTheme = BoardTheme.CLASSIC.name();
        int customLightColor = 0xEEEED2;
        int customDarkColor = 0x769656;
        String pieceThemeId = PieceThemeManager.DEFAULT_THEME_ID;
        float pieceScale = 0.80f;
        String coordinateMode = CoordinateMode.INSIDE.name();
        boolean showLegalMoves = true;
        boolean showLastMove = true;

        String animationStyle = AnimationStyle.SMOOTH_EASE.name();
        float dragScaleMultiplier = 1.20f;

        boolean soundEnabled = true;
        float soundVolume = 0.70f;
        String soundPackMode = SoundPackMode.CHESS.name();
        String defaultBotDifficulty = BotDifficulty.AMATEUR.name();
        String botDifficulty;
        int botTimeLimitMs = 2000;
        String invitePrivacyMode = InvitePrivacyMode.NORMAL.name();
        List<String> ignoredPlayers = new ArrayList<>();
        List<String> whitelistPlayers = new ArrayList<>();

    }

    private BoardTheme boardTheme = BoardTheme.CLASSIC;
    private int customLightColor = 0xEEEED2;
    private int customDarkColor = 0x769656;
    private String pieceThemeId = PieceThemeManager.DEFAULT_THEME_ID;
    private float pieceScale = 0.80f;
    private CoordinateMode coordinateMode = CoordinateMode.INSIDE;
    private boolean showLegalMoves = true;
    private boolean showLastMove = true;

    private AnimationStyle animationStyle = AnimationStyle.SMOOTH_EASE;
    private float dragScaleMultiplier = 1.20f;

    private boolean soundEnabled = true;
    private float soundVolume = 0.70f;
    private SoundPackMode soundPackMode = SoundPackMode.CHESS;
    private BotDifficulty defaultBotDifficulty = BotDifficulty.AMATEUR;
    private int botTimeLimitMs = 2000;
    private InvitePrivacyMode invitePrivacyMode = InvitePrivacyMode.NORMAL;
    private List<String> ignoredPlayers = new ArrayList<>();
    private List<String> whitelistPlayers = new ArrayList<>();

    private boolean loaded = false;

    private ChessConfig() {
    }

    public static ChessConfig get() {
        if (!INSTANCE.loaded) {
            INSTANCE.load();
        }
        return INSTANCE;
    }

    public synchronized void load() {
        this.loaded = true;
        if (!Files.exists(CONFIG_PATH)) {
            save();
            return;
        }

        try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
            ConfigData data = GSON.fromJson(reader, ConfigData.class);
            if (data != null) {
                if ("GRAPHITE".equalsIgnoreCase(data.boardTheme)) {
                    this.boardTheme = BoardTheme.SLATE;
                } else {
                    this.boardTheme = parseEnum(BoardTheme.class, data.boardTheme, BoardTheme.CLASSIC);
                }
                this.customLightColor = data.customLightColor & 0x00FFFFFF;
                this.customDarkColor = data.customDarkColor & 0x00FFFFFF;
                this.pieceThemeId = (data.pieceThemeId != null && !data.pieceThemeId.isBlank())
                        ? data.pieceThemeId.trim()
                        : PieceThemeManager.DEFAULT_THEME_ID;
                this.pieceScale = clampFloat(data.pieceScale, 0.65f, 0.95f);
                this.coordinateMode = parseEnum(CoordinateMode.class, data.coordinateMode, CoordinateMode.INSIDE);
                this.showLegalMoves = data.showLegalMoves;
                this.showLastMove = data.showLastMove;

                this.animationStyle = parseEnum(AnimationStyle.class, data.animationStyle, AnimationStyle.SMOOTH_EASE);
                this.dragScaleMultiplier = clampFloat(data.dragScaleMultiplier, 1.0f, 1.4f);

                this.soundEnabled = data.soundEnabled;
                this.soundVolume = clampFloat(data.soundVolume, 0.0f, 1.0f);
                this.soundPackMode = parseEnum(SoundPackMode.class, data.soundPackMode, SoundPackMode.CHESS);

                String diffRaw = (data.defaultBotDifficulty != null && !data.defaultBotDifficulty.isBlank())
                        ? data.defaultBotDifficulty
                        : data.botDifficulty;
                this.defaultBotDifficulty = parseLegacyBotDifficulty(diffRaw);
                if (this.defaultBotDifficulty == null) {
                    this.defaultBotDifficulty = BotDifficulty.AMATEUR;
                }

                this.botTimeLimitMs = clampInt(data.botTimeLimitMs, 500, 5000);
                this.invitePrivacyMode = parseEnum(InvitePrivacyMode.class, data.invitePrivacyMode, InvitePrivacyMode.NORMAL);
                this.ignoredPlayers = normalizeNameList(data.ignoredPlayers);
                this.whitelistPlayers = normalizeNameList(data.whitelistPlayers);
            }
        } catch (Exception e) {
            TwoDChessMod.LOGGER.warn("Failed to load config from {}", CONFIG_PATH, e);
        }

        if (this.defaultBotDifficulty == null) {
            this.defaultBotDifficulty = BotDifficulty.AMATEUR;
        }
    }

    private static BotDifficulty parseLegacyBotDifficulty(String raw) {
        if (raw == null || raw.isBlank()) {
            return BotDifficulty.AMATEUR;
        }
        String upper = raw.trim().toUpperCase();
        return switch (upper) {
            case "EASY" -> BotDifficulty.NOVICE;
            case "MEDIUM" -> BotDifficulty.AMATEUR;
            case "HARD" -> BotDifficulty.CANDIDATE;
            default -> parseEnum(BotDifficulty.class, upper, BotDifficulty.AMATEUR);
        };
    }

    public synchronized void save() {
        if (this.defaultBotDifficulty == null) {
            this.defaultBotDifficulty = BotDifficulty.AMATEUR;
        }

        ConfigData data = new ConfigData();
        data.boardTheme = this.boardTheme.name();
        data.customLightColor = this.customLightColor & 0x00FFFFFF;
        data.customDarkColor = this.customDarkColor & 0x00FFFFFF;
        data.pieceThemeId = getPieceThemeId();
        data.pieceScale = this.pieceScale;
        data.coordinateMode = this.coordinateMode.name();
        data.showLegalMoves = this.showLegalMoves;
        data.showLastMove = this.showLastMove;

        data.animationStyle = this.animationStyle.name();
        data.dragScaleMultiplier = this.dragScaleMultiplier;

        data.soundEnabled = this.soundEnabled;
        data.soundVolume = this.soundVolume;
        data.soundPackMode = this.soundPackMode.name();
        data.defaultBotDifficulty = this.defaultBotDifficulty.name();
        data.botTimeLimitMs = this.botTimeLimitMs;
        this.ignoredPlayers = normalizeNameList(this.ignoredPlayers);
        this.whitelistPlayers = normalizeNameList(this.whitelistPlayers);
        data.invitePrivacyMode = this.invitePrivacyMode.name();
        data.ignoredPlayers = new ArrayList<>(this.ignoredPlayers);
        data.whitelistPlayers = new ArrayList<>(this.whitelistPlayers);

        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (Exception e) {
            TwoDChessMod.LOGGER.warn("Failed to save config to {}", CONFIG_PATH, e);
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumClass, String raw, E fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumClass, raw.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return fallback;
        }
    }

    private static float clampFloat(float val, float min, float max) {
        if (Float.isNaN(val)) {
            return min;
        }
        return Math.max(min, Math.min(max, val));
    }

    private static int clampInt(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    public BoardTheme getBoardTheme() {
        return boardTheme;
    }

    public void setBoardTheme(BoardTheme boardTheme) {
        this.boardTheme = boardTheme;
        save();
    }

    public void cycleBoardTheme() {
        this.boardTheme = this.boardTheme.next();
        save();
    }

    public int getCustomLightColor() {
        return customLightColor;
    }

    public void setCustomLightColor(int customLightColor) {
        this.customLightColor = customLightColor & 0x00FFFFFF;
    }

    public int getCustomDarkColor() {
        return customDarkColor;
    }

    public void setCustomDarkColor(int customDarkColor) {
        this.customDarkColor = customDarkColor & 0x00FFFFFF;
    }

    public float getPieceScale() {
        return pieceScale;
    }

    public void setPieceScale(float pieceScale) {
        this.pieceScale = clampFloat(pieceScale, 0.65f, 0.95f);
    }

    public CoordinateMode getCoordinateMode() {
        return coordinateMode;
    }

    public void setCoordinateMode(CoordinateMode coordinateMode) {
        this.coordinateMode = coordinateMode;
    }

    public boolean isShowLegalMoves() {
        return showLegalMoves;
    }

    public void setShowLegalMoves(boolean showLegalMoves) {
        this.showLegalMoves = showLegalMoves;
    }

    public boolean isShowLastMove() {
        return showLastMove;
    }

    public void setShowLastMove(boolean showLastMove) {
        this.showLastMove = showLastMove;
    }

    public AnimationStyle getAnimationStyle() {
        return animationStyle;
    }

    public void setAnimationStyle(AnimationStyle animationStyle) {
        this.animationStyle = animationStyle;
    }

    public float getDragScaleMultiplier() {
        return dragScaleMultiplier;
    }

    public void setDragScaleMultiplier(float dragScaleMultiplier) {
        this.dragScaleMultiplier = clampFloat(dragScaleMultiplier, 1.0f, 1.4f);
    }

    public boolean isSoundEnabled() {
        return soundEnabled;
    }

    public void setSoundEnabled(boolean soundEnabled) {
        this.soundEnabled = soundEnabled;
    }

    public void toggleSound() {
        this.soundEnabled = !this.soundEnabled;
        save();
    }

    public float getSoundVolume() {
        return soundVolume;
    }

    public void setSoundVolume(float soundVolume) {
        this.soundVolume = clampFloat(soundVolume, 0.0f, 1.0f);
    }

    public BotDifficulty getBotDifficulty() {
        return defaultBotDifficulty != null ? defaultBotDifficulty : BotDifficulty.AMATEUR;
    }

    public void setBotDifficulty(BotDifficulty botDifficulty) {
        this.defaultBotDifficulty = botDifficulty != null ? botDifficulty : BotDifficulty.AMATEUR;
        save();
    }

    public void setDefaultBotDifficultyOnly(BotDifficulty difficulty) {
        this.defaultBotDifficulty = difficulty != null ? difficulty : BotDifficulty.AMATEUR;
    }

    public int getBotTimeLimitMs() {
        return botTimeLimitMs;
    }

    public void setBotTimeLimitMs(int botTimeLimitMs) {
        this.botTimeLimitMs = clampInt(botTimeLimitMs, 500, 5000);
    }

    private static List<String> normalizeNameList(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String item : raw) {
            if (item != null && !item.isBlank()) {
                unique.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        return new ArrayList<>(unique);
    }

    public InvitePrivacyMode getInvitePrivacyMode() {
        return invitePrivacyMode;
    }

    public void setInvitePrivacyMode(InvitePrivacyMode invitePrivacyMode) {
        this.invitePrivacyMode = invitePrivacyMode != null ? invitePrivacyMode : InvitePrivacyMode.NORMAL;
    }

    public List<String> getIgnoredPlayers() {
        return new ArrayList<>(ignoredPlayers);
    }

    public void setIgnoredPlayers(List<String> ignoredPlayers) {
        this.ignoredPlayers = normalizeNameList(ignoredPlayers);
    }

    public List<String> getWhitelistPlayers() {
        return new ArrayList<>(whitelistPlayers);
    }

    public void setWhitelistPlayers(List<String> whitelistPlayers) {
        this.whitelistPlayers = normalizeNameList(whitelistPlayers);
    }

    public boolean isPlayerIgnored(String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        return ignoredPlayers.contains(name.trim().toLowerCase(Locale.ROOT));
    }

    public boolean setPlayerIgnored(String name, boolean ignored) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String lower = name.trim().toLowerCase(Locale.ROOT);
        if (ignored) {
            if (!ignoredPlayers.contains(lower)) {
                ignoredPlayers.add(lower);
            }
        } else {
            ignoredPlayers.remove(lower);
        }
        save();
        return ignored;
    }

    public boolean toggleIgnoredPlayer(String name) {
        boolean nowIgnored = !isPlayerIgnored(name);
        return setPlayerIgnored(name, nowIgnored);
    }

    public SoundPackMode getSoundPackMode() {
        return soundPackMode != null ? soundPackMode : SoundPackMode.CHESS;
    }

    public void setSoundPackMode(SoundPackMode soundPackMode) {
        this.soundPackMode = soundPackMode != null ? soundPackMode : SoundPackMode.CHESS;
    }

    public String getPieceThemeId() {
        return (pieceThemeId != null && !pieceThemeId.isBlank()) ? pieceThemeId : PieceThemeManager.DEFAULT_THEME_ID;
    }

    public void setPieceThemeId(String pieceThemeId) {
        this.pieceThemeId = (pieceThemeId != null && !pieceThemeId.isBlank())
                ? pieceThemeId.trim()
                : PieceThemeManager.DEFAULT_THEME_ID;
    }
}