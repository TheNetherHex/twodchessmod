package io.github.hex00.twodchessmod.client;

import io.github.hex00.twodchessmod.TwoDChessMod;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.EnumMap;
import java.util.Map;

public final class BotAvatars {
    private static final Map<BotDifficulty, ResourceLocation> RESOLVED = new EnumMap<>(BotDifficulty.class);
    private static boolean loaded = false;

    private BotAvatars() {
    }

    private static ResourceLocation tex(String fileName) {
        return ResourceLocation.fromNamespaceAndPath(TwoDChessMod.MOD_ID, "textures/gui/" + fileName);
    }

    public static void reload() {
        loaded = true;
        RESOLVED.clear();
        ResourceManager manager = Minecraft.getInstance().getResourceManager();

        for (BotDifficulty diff : BotDifficulty.values()) {
            ResourceLocation specific = tex("bot_" + diff.name().toLowerCase() + ".png");
            if (manager.getResource(specific).isPresent()) {
                RESOLVED.put(diff, specific);
                continue;
            }
            ResourceLocation tierFallback = tex(switch (diff) {
                case WOOD, NOVICE, APPRENTICE -> "bot_easy.png";
                case AMATEUR, CLUB -> "bot_medium.png";
                case CANDIDATE, MASTER, GRANDMASTER -> "bot_hard.png";
            });
            if (manager.getResource(tierFallback).isPresent()) {
                RESOLVED.put(diff, tierFallback);
            }
        }
    }

    public static ResourceLocation getIfAvailable(BotDifficulty difficulty) {
        if (!loaded) {
            reload();
        }
        return RESOLVED.get(difficulty);
    }
}