package io.github.hex00.twodchessmod.client;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class ChessSounds {
    public static final SoundEvent MOVE = create("move");
    public static final SoundEvent CASTLE = create("castle");
    public static final SoundEvent CAPTURE = create("capture");
    public static final SoundEvent CHECK = create("check");
    public static final SoundEvent VICTORY = create("victory");
    public static final SoundEvent DEFEAT = create("defeat");
    public static final SoundEvent DRAW = create("draw");
    public static final SoundEvent LOW_TIME = create("low_time");
    public static final SoundEvent CHALLENGE = create("challenge");
    public static final SoundEvent NOTIFY = create("notify");
    public static final SoundEvent SELECT = create("select");
    public static final SoundEvent ERROR = create("error");

    private ChessSounds() {
    }

    private static SoundEvent create(String path) {
        return SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(TwoDChessMod.MOD_ID, path)
        );
    }

    private static boolean isChessPack() {
        return ChessConfig.get().getSoundPackMode() == ChessConfig.SoundPackMode.CHESS;
    }

    public static void playMove() {
        if (isChessPack()) {
            play(MOVE, 1.0f, 0.85f);
        } else {
            play(SoundEvents.UI_BUTTON_CLICK, 1.25f, 0.45f);
        }
    }

    public static void playCastle() {
        if (isChessPack()) {
            play(CASTLE, 1.0f, 0.85f);
        } else {
            playMove();
            CompletableFuture.runAsync(
                    () -> Minecraft.getInstance().execute(ChessSounds::playMove),
                    CompletableFuture.delayedExecutor(75L, TimeUnit.MILLISECONDS)
            );
        }
    }

    public static void playCapture() {
        if (isChessPack()) {
            play(CAPTURE, 1.0f, 0.85f);
        } else {
            play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.85f, 0.45f);
        }
    }

    public static void playCheck() {
        if (isChessPack()) {
            play(CHECK, 1.0f, 0.90f);
        } else {
            play(SoundEvents.NOTE_BLOCK_PLING, 1.45f, 0.65f);
        }
    }

    public static void playVictory() {
        if (isChessPack()) {
            play(VICTORY, 1.0f, 0.90f);
        } else {
            play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.65f);
        }
    }

    public static void playDefeat() {
        if (isChessPack()) {
            play(DEFEAT, 1.0f, 0.90f);
        } else {
            play(SoundEvents.NOTE_BLOCK_BASS, 0.70f, 0.65f);
        }
    }

    public static void playDraw() {
        if (isChessPack()) {
            play(DRAW, 1.0f, 0.85f);
        } else {
            play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.85f, 0.55f);
        }
    }

    public static void playGameOver() {
        playVictory();
    }

    public static void playLowTime() {
        if (isChessPack()) {
            play(LOW_TIME, 1.0f, 0.90f);
        } else {
            play(SoundEvents.NOTE_BLOCK_HAT, 1.50f, 0.60f);
        }
    }

    public static void playChallenge() {
        if (isChessPack()) {
            play(CHALLENGE, 1.0f, 0.85f);
        } else {
            play(SoundEvents.NOTE_BLOCK_BELL, 1.20f, 0.60f);
        }
    }

    public static void playNotify() {
        if (isChessPack()) {
            play(NOTIFY, 1.0f, 0.85f);
        } else {
            play(SoundEvents.NOTE_BLOCK_CHIME, 1.15f, 0.55f);
        }
    }

    public static void playSelect() {
        if (isChessPack()) {
            play(SELECT, 1.0f, 0.80f);
        } else {
            play(SoundEvents.UI_BUTTON_CLICK, 1.05f, 0.45f);
        }
    }

    public static void playError() {
        if (isChessPack()) {
            play(ERROR, 1.0f, 0.85f);
        } else {
            play(SoundEvents.VILLAGER_NO, 1.10f, 0.55f);
        }
    }

    private static void play(Holder<SoundEvent> soundHolder, float pitch, float baseVolume) {
        play(soundHolder.value(), pitch, baseVolume);
    }

    private static void play(SoundEvent soundEvent, float pitch, float baseVolume) {
        ChessConfig cfg = ChessConfig.get();
        if (!cfg.isSoundEnabled() || cfg.getSoundVolume() <= 0.0f) {
            return;
        }
        float finalVolume = baseVolume * cfg.getSoundVolume();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, pitch, finalVolume));
    }
}