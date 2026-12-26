package io.github.hex00.twodchessmod.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;

public final class ChessHighlightTextures {
    private static final int SIZE = 64;

    private static boolean initialized = false;
    private static ResourceLocation legalDotTexture;
    private static ResourceLocation captureRingTexture;
    private static ResourceLocation checkGlowTexture;
    private static ResourceLocation arrowShaftTexture;
    private static ResourceLocation arrowHeadTexture;
    private static ResourceLocation settingsGearTexture;

    private static DynamicTexture legalDotDynamic;
    private static DynamicTexture captureRingDynamic;
    private static DynamicTexture checkGlowDynamic;
    private static DynamicTexture arrowShaftDynamic;
    private static DynamicTexture arrowHeadDynamic;
    private static DynamicTexture settingsGearDynamic;

    private ChessHighlightTextures() {
    }

    public static void ensureGenerated() {
        if (initialized) {
            return;
        }
        initialized = true;

        TextureManager textureManager = Minecraft.getInstance().getTextureManager();

        legalDotDynamic = new DynamicTexture(createDotImage());
        legalDotTexture = textureManager.register("twodchessmod_legal_dot", legalDotDynamic);

        captureRingDynamic = new DynamicTexture(createCaptureRingImage());
        captureRingTexture = textureManager.register("twodchessmod_capture_ring", captureRingDynamic);

        checkGlowDynamic = new DynamicTexture(createCheckGlowImage());
        checkGlowTexture = textureManager.register("twodchessmod_check_glow", checkGlowDynamic);

        arrowShaftDynamic = new DynamicTexture(createArrowShaftImage());
        arrowShaftTexture = textureManager.register("twodchessmod_arrow_shaft", arrowShaftDynamic);

        arrowHeadDynamic = new DynamicTexture(createArrowHeadImage());
        arrowHeadTexture = textureManager.register("twodchessmod_arrow_head", arrowHeadDynamic);

        settingsGearDynamic = new DynamicTexture(createSettingsGearImage());
        settingsGearTexture = textureManager.register("twodchessmod_settings_gear", settingsGearDynamic);
    }

    public static ResourceLocation getSettingsGear() {
        ensureGenerated();
        return settingsGearTexture;
    }

    public static ResourceLocation getLegalDot() {
        ensureGenerated();
        return legalDotTexture;
    }

    public static ResourceLocation getCaptureRing() {
        ensureGenerated();
        return captureRingTexture;
    }

    public static ResourceLocation getCheckGlow() {
        ensureGenerated();
        return checkGlowTexture;
    }

    public static ResourceLocation getArrowShaft() {
        ensureGenerated();
        return arrowShaftTexture;
    }

    public static ResourceLocation getArrowHead() {
        ensureGenerated();
        return arrowHeadTexture;
    }

    public static void dispose() {
        if (!initialized) {
            return;
        }
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        release(textureManager, legalDotTexture, legalDotDynamic);
        release(textureManager, captureRingTexture, captureRingDynamic);
        release(textureManager, checkGlowTexture, checkGlowDynamic);
        release(textureManager, arrowShaftTexture, arrowShaftDynamic);
        release(textureManager, arrowHeadTexture, arrowHeadDynamic);
        release(textureManager, settingsGearTexture, settingsGearDynamic);

        legalDotTexture = null;
        captureRingTexture = null;
        checkGlowTexture = null;
        arrowShaftTexture = null;
        arrowHeadTexture = null;
        legalDotDynamic = null;
        captureRingDynamic = null;
        checkGlowDynamic = null;
        arrowShaftDynamic = null;
        arrowHeadDynamic = null;
        initialized = false;
        settingsGearTexture = null; settingsGearDynamic = null;
    }

    private static void release(TextureManager tm, ResourceLocation loc, DynamicTexture tex) {
        if (loc != null) {
            tm.release(loc);
        }
        if (tex != null) {
            tex.close();
        }
    }

    private static NativeImage createDotImage() {
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        float center = (SIZE - 1) / 2.0f;
        float radius = 28.0f;
        float feather = 2.0f;

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float dx = x - center;
                float dy = y - center;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float cov = clamp01((radius - dist) / feather + 0.5f);
                int alpha = Math.round(82 * cov);
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(alpha, 0, 0, 0));
            }
        }
        return image;
    }

    private static NativeImage createCaptureRingImage() {
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        float center = (SIZE - 1) / 2.0f;
        float outerRadius = 29.5f;
        float innerRadius = 23.5f;
        float feather = 1.6f;

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float dx = x - center;
                float dy = y - center;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float outerCov = clamp01((outerRadius - dist) / feather + 0.5f);
                float innerCov = clamp01((dist - innerRadius) / feather + 0.5f);
                float cov = outerCov * innerCov;
                int alpha = Math.round(98 * cov);
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(alpha, 0, 0, 0));
            }
        }
        return image;
    }

    private static NativeImage createCheckGlowImage() {
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        float center = (SIZE - 1) / 2.0f;
        float maxRadius = SIZE / 2.0f;

        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                float dx = x - center;
                float dy = y - center;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float t = clamp01(1.0f - dist / maxRadius);
                float falloff = (float) Math.pow(t, 0.55);
                int alpha = Math.round(70 + 185 * falloff);
                if (dist > maxRadius - 2.0f) {
                    alpha = Math.round(alpha * clamp01((maxRadius - dist) / 2.0f));
                }
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(alpha, 35, 35, 240));
            }
        }
        return image;
    }

    private static NativeImage createArrowShaftImage() {
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        for (int y = 0; y < SIZE; y++) {
            float distFromEdge = Math.min(y + 0.5f, (SIZE - 0.5f) - y);
            float cov = clamp01(distFromEdge / 2.5f);
            int alpha = Math.round(255 * cov);
            int pixel = FastColor.ABGR32.color(alpha, 255, 255, 255);
            for (int x = 0; x < SIZE; x++) {
                image.setPixelRGBA(x, y, pixel);
            }
        }
        return image;
    }

    private static NativeImage createArrowHeadImage() {
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        float centerY = (SIZE - 1) / 2.0f;

        for (int y = 0; y < SIZE; y++) {
            float dy = Math.abs(y - centerY);
            for (int x = 0; x < SIZE; x++) {
                float halfH = 30.0f * (1.0f - (x / 61.0f));
                int alpha = 0;
                if (halfH > 0.0f) {
                    float cov = clamp01((halfH - dy) / 1.8f + 0.5f);
                    alpha = Math.round(255 * cov);
                }
                image.setPixelRGBA(x, y, FastColor.ABGR32.color(alpha, 255, 255, 255));
            }
        }
        return image;
    }
    private static NativeImage createSettingsGearImage() {
        String[] mask = {
                "......####......",
                "......####......",
                "..##..####..##..",
                "..############..",
                "...##++++++##...",
                "...#+++..+++#...",
                "####+......+####",
                "####+......+####",
                "####+......+####",
                "####+......+####",
                "...#+++..+++#...",
                "...##++++++##...",
                "..############..",
                "..##..####..##..",
                "......####......",
                "......####......"
        };
        NativeImage image = new NativeImage(16, 16, false);
        int body = FastColor.ABGR32.color(255, 232, 232, 232);
        int bevel = FastColor.ABGR32.color(255, 168, 168, 168);
        for (int y = 0; y < 16; y++) {
            String row = mask[y];
            for (int x = 0; x < 16; x++) {
                char c = row.charAt(x);
                int px = switch (c) {
                    case '#' -> body;
                    case '+' -> bevel;
                    default -> 0;
                };
                image.setPixelRGBA(x, y, px);
            }
        }
        return image;
    }

    private static float clamp01(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}