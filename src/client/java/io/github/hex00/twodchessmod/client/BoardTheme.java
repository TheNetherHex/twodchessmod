package io.github.hex00.twodchessmod.client;

public enum BoardTheme {
    CLASSIC("theme.twodchessmod.classic", 0xFFEEEED2, 0xFF769656, 0xFF2B2B2B, 0x80F6F669, 0x99F7EC59),
    WOOD("theme.twodchessmod.wood", 0xFFF0D9B5, 0xFFB58863, 0xFF4A2E1B, 0x80E8C547, 0x99FFE066),
    SLATE("theme.twodchessmod.slate", 0xFFD9DCE0, 0xFF5D6670, 0xFF1F2328, 0x806FA8DC, 0x999FC5E8),
    NETHER("theme.twodchessmod.nether", 0xFFD8B4A0, 0xFF7A2E2E, 0xFF2D1111, 0x80E69138, 0x99F6B26B),
    CUSTOM("theme.twodchessmod.custom", 0xFFEEEED2, 0xFF769656, 0xFF2B2B2B, 0x80F6F669, 0x99F7EC59);

    private final String translationKey;
    private final int lightSquare;
    private final int darkSquare;
    private final int border;
    private final int lastMove;
    private final int selected;

    BoardTheme(
            String translationKey,
            int lightSquare,
            int darkSquare,
            int border,
            int lastMove,
            int selected
    ) {
        this.translationKey = translationKey;
        this.lightSquare = lightSquare;
        this.darkSquare = darkSquare;
        this.border = border;
        this.lastMove = lastMove;
        this.selected = selected;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public int getLightSquare() {
        if (this == CUSTOM) {
            return 0xFF000000 | (ChessConfig.get().getCustomLightColor() & 0x00FFFFFF);
        }
        return lightSquare;
    }

    public int getDarkSquare() {
        if (this == CUSTOM) {
            return 0xFF000000 | (ChessConfig.get().getCustomDarkColor() & 0x00FFFFFF);
        }
        return darkSquare;
    }

    public int getBorder() {
        return border;
    }

    public int getLastMove() {
        return lastMove;
    }

    public int getSelected() {
        return selected;
    }

    public BoardTheme next() {
        BoardTheme[] values = values();
        return values[(ordinal() + 1) % values.length];
    }
}