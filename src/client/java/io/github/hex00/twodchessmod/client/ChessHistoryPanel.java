package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Side;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class ChessHistoryPanel {
    private int scrollOffset = 0;
    private int lastHistorySize = 0;

    public void resetLastSize(int size) {
        this.lastHistorySize = size;
    }

    public void syncSize(List<String> history, Runnable onResetToEmpty) {
        if (history.size() != this.lastHistorySize) {
            if (history.isEmpty() && this.lastHistorySize > 0 && onResetToEmpty != null) {
                onResetToEmpty.run();
            }
            this.lastHistorySize = history.size();
            this.scrollOffset = Integer.MAX_VALUE;
        }
    }

    public void handleScroll(double scrollY) {
        if (scrollY > 0) {
            this.scrollOffset = Math.max(0, this.scrollOffset - 1);
        } else if (scrollY < 0) {
            this.scrollOffset++;
        }
    }

    public void render(
            GuiGraphics guiGraphics,
            Font font,
            ChessGameState gameState,
            int historyX,
            int historyY,
            int historyWidth,
            int historyHeight,
            boolean showCopyBlockedMsg
    ) {
        guiGraphics.fill(historyX - 1, historyY - 1, historyX + historyWidth + 1, historyY + historyHeight + 1, ChessScreen.COLOR_PANEL_BORDER);
        guiGraphics.fill(historyX, historyY, historyX + historyWidth, historyY + historyHeight, ChessScreen.COLOR_PANEL_BG);

        int headerH = font.lineHeight + 8;
        guiGraphics.fill(historyX, historyY, historyX + historyWidth, historyY + headerH, ChessScreen.COLOR_PANEL_DARK);
        guiGraphics.fill(historyX, historyY + headerH, historyX + historyWidth, historyY + headerH + 1, ChessScreen.COLOR_PANEL_BORDER);

        int pad = 5;
        int innerX = historyX + pad;
        guiGraphics.drawString(font, Component.translatable("gui.twodchessmod.history_title"), innerX, historyY + 4, ChessScreen.COLOR_INFO, false);

        int bottomReserve = 25;
        boolean showPremove = !showCopyBlockedMsg && gameState.hasPremoves();
        int hintTopY = historyY + historyHeight - bottomReserve;

        if (showCopyBlockedMsg) {
            Component msg = Component.translatable("gui.twodchessmod.copy_moves_online_locked");
            int msgH = font.split(msg, historyWidth - 8).size() * (font.lineHeight + 1) + 4;
            hintTopY -= msgH;
            ChessScreen.drawWrappedText(guiGraphics, font, msg, historyX + 4, hintTopY + 2, historyWidth - 8, ChessScreen.COLOR_WARNING);
        } else if (showPremove) {
            Component msg = Component.translatable("gui.twodchessmod.premove_hint");
            int msgH = font.split(msg, historyWidth - 8).size() * (font.lineHeight + 1) + 4;
            hintTopY -= msgH;
            ChessScreen.drawWrappedText(guiGraphics, font, msg, historyX + 4, hintTopY + 2, historyWidth - 8, 0xFFE57373);
        }

        int y = historyY + headerH + 5;
        List<String> moves = gameState.getMoveHistory();
        int pairCount = (moves.size() + 1) / 2;

        int lineHeight = font.lineHeight + 2;
        int availableH = Math.max(lineHeight, hintTopY - 2 - y);
        int maxVisibleLines = Math.max(1, availableH / lineHeight);
        int maxScroll = Math.max(0, pairCount - maxVisibleLines);
        this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, maxScroll));

        ChessGameState.GameMode mode = gameState.getMode();
        int whiteMoveColor;
        int blackMoveColor;
        if (mode == ChessGameState.GameMode.LOCAL || gameState.isSpectating()) {
            whiteMoveColor = 0xFFF4EFE6;
            blackMoveColor = 0xFF7EC8E3;
        } else {
            Side mySide = (mode == ChessGameState.GameMode.ONLINE) ? gameState.getOnlineMySide() : gameState.getHumanSide();
            whiteMoveColor = (mySide == Side.WHITE) ? 0xFF9CE359 : 0xFFE0DDD6;
            blackMoveColor = (mySide == Side.BLACK) ? 0xFF9CE359 : 0xFFE0DDD6;
        }

        boolean twoColumns = historyWidth >= 148;
        int numColW = Math.max(20, font.width("99. ") + 2);
        int whiteColX = innerX + numColW;
        int blackColX = whiteColX + (historyWidth - pad * 2 - numColW) / 2;

        for (int i = 0; i < maxVisibleLines && (scrollOffset + i) < pairCount; i++) {
            int pairIdx = scrollOffset + i;
            int whiteIdx = pairIdx * 2;
            int blackIdx = whiteIdx + 1;

            int lineY = y + i * lineHeight;
            String numStr = (pairIdx + 1) + ".";
            guiGraphics.drawString(font, numStr, innerX, lineY, ChessScreen.COLOR_MUTED, false);

            String wMove = moves.get(whiteIdx);
            if (twoColumns) {
                guiGraphics.drawString(font, wMove, whiteColX, lineY, whiteMoveColor, false);
                if (blackIdx < moves.size()) {
                    guiGraphics.drawString(font, moves.get(blackIdx), blackColX, lineY, blackMoveColor, false);
                }
            } else {
                int curX = innerX + font.width(numStr + " ");
                guiGraphics.drawString(font, wMove, curX, lineY, whiteMoveColor, false);
                curX += font.width(wMove) + 4;
                if (blackIdx < moves.size()) {
                    guiGraphics.drawString(font, moves.get(blackIdx), curX, lineY, blackMoveColor, false);
                }
            }
        }
    }
}