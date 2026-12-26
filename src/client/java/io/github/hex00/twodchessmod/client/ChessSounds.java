package io.github.hex00.twodchessmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class ChessSounds {
    private ChessSounds() {
    }

    public static void playMove() {
        play(SoundEvents.UI_BUTTON_CLICK, 1.25f, 0.45f);
    }

    public static void playCapture() {
        play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.85f, 0.45f);
    }

    public static void playCheck() {
        play(SoundEvents.NOTE_BLOCK_PLING, 1.45f, 0.65f);
    }

    public static void playGameOver() {
        play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.65f);
    }

    private static void play(Holder<SoundEvent> soundHolder, float pitch, float baseVolume) {
        play(soundHolder.value(), pitch, baseVolume);
    }

    private static void play(SoundEvent soundEvent, float pitch, float volume) {
        ChessConfig cfg = ChessConfig.get();
        if (!cfg.isSoundEnabled() || cfg.getSoundVolume() <= 0.0f) {
            return;
        }
        float finalVolume = volume * cfg.getSoundVolume();
        Minecraft client = Minecraft.getInstance();
        client.getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, pitch, finalVolume));
    }
}