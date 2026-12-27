package io.github.hex00.twodchessmod.chess;

public enum MatchStatus {
    PLAYING,
    CHECKMATE,
    STALEMATE,
    DRAW,
    DRAW_AGREED,
    RESIGN,
    TIMEOUT,
    DISCONNECT;

    public boolean isEnded() {
        return this != PLAYING;
    }

    public static MatchStatus fromCode(String code) {
        if (code == null || code.isBlank()) {
            return PLAYING;
        }
        try {
            return valueOf(code);
        } catch (IllegalArgumentException ignored) {
            return PLAYING;
        }
    }
}