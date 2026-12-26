package io.github.hex00.twodchessmod.client;

public enum BotDifficulty {
    WOOD("difficulty.twodchessmod.wood", "200"),
    NOVICE("difficulty.twodchessmod.novice", "450"),
    APPRENTICE("difficulty.twodchessmod.apprentice", "700"),
    AMATEUR("difficulty.twodchessmod.amateur", "1000"),
    CLUB("difficulty.twodchessmod.club", "1350"),
    CANDIDATE("difficulty.twodchessmod.candidate", "1700"),
    MASTER("difficulty.twodchessmod.master", "2000"),
    GRANDMASTER("difficulty.twodchessmod.grandmaster", "2200+");

    private final String translationKey;
    private final String eloLabel;

    BotDifficulty(String translationKey, String eloLabel) {
        this.translationKey = translationKey;
        this.eloLabel = eloLabel;
    }

    public String getTranslationKey() {
        return translationKey;
    }

    public String getEloLabel() {
        return eloLabel;
    }
}