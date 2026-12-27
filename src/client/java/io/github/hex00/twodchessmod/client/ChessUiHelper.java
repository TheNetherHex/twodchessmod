package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Piece;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.UUID;

public final class ChessUiHelper {
    public static final int COLOR_SURFACE_MAIN = 0xE6302E2B;
    public static final int COLOR_PANEL_BG = 0xF2262522;
    public static final int COLOR_PANEL_DARK = 0xF221201D;
    public static final int COLOR_PANEL_BORDER = 0xFF3D3B38;
    public static final int COLOR_ACTIVE_BORDER = 0xFF81B64C;
    public static final int COLOR_INFO = 0xFFEEEEEE;
    public static final int COLOR_MUTED = 0xFFB0ADA8;
    public static final int COLOR_WARNING = 0xFFFF6B6B;

    private ChessUiHelper() {
    }

    public static void drawPieceFitted(
            GuiGraphics guiGraphics,
            PieceTextures.SpriteInfo sprite,
            int boxX,
            int boxY,
            int boxSize,
            int maxPieceSize
    ) {
        if (sprite == null || sprite.cropW() <= 0 || sprite.cropH() <= 0) {
            return;
        }
        float scale = Math.min((float) maxPieceSize / sprite.cropW(), (float) maxPieceSize / sprite.cropH());
        int dw = Math.max(1, Math.round(sprite.cropW() * scale));
        int dh = Math.max(1, Math.round(sprite.cropH() * scale));
        int x = boxX + (boxSize - dw) / 2;
        int y = boxY + (boxSize - dh) / 2;
        guiGraphics.blit(
                sprite.location(),
                x, y, dw, dh,
                (float) sprite.cropX(), (float) sprite.cropY(),
                sprite.cropW(), sprite.cropH(),
                sprite.width(), sprite.height()
        );
    }

    public static ResourceLocation resolvePlayerSkin(UUID uuid, String fallbackName) {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener conn = mc.getConnection();
        if (conn != null) {
            if (uuid != null) {
                PlayerInfo info = conn.getPlayerInfo(uuid);
                if (info != null) {
                    return info.getSkin().texture();
                }
            }
            if (fallbackName != null && !fallbackName.isBlank()) {
                for (PlayerInfo info : conn.getOnlinePlayers()) {
                    if (info.getProfile().getName().equalsIgnoreCase(fallbackName)) {
                        return info.getSkin().texture();
                    }
                }
            }
        }
        return uuid != null ? DefaultPlayerSkin.get(uuid).texture() : DefaultPlayerSkin.getDefaultTexture();
    }

    public static int drawWrappedText(GuiGraphics guiGraphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        int currentY = y;
        for (FormattedCharSequence line : lines) {
            guiGraphics.drawString(font, line, x, currentY, color, false);
            currentY += font.lineHeight + 1;
        }
        return currentY;
    }
}