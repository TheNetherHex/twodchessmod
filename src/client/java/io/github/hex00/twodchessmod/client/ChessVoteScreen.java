package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Side;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hex00.twodchessmod.chess.TimeControl;
import io.github.hex00.twodchessmod.network.VoteCancelC2SPayload;
import io.github.hex00.twodchessmod.network.VoteReadyC2SPayload;
import io.github.hex00.twodchessmod.network.VoteSelectC2SPayload;
import io.github.hex00.twodchessmod.network.VoteStateS2CPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ChessVoteScreen extends Screen {
    private static final int COLOR_BACKDROP = 0xB8181715;
    private static final int COLOR_PANEL_BG = 0xF5262522;
    private static final int COLOR_PANEL_DARK = 0xF51E1D1A;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3B38;
    private static final int COLOR_ACTIVE_BORDER = 0xFF81B64C;
    private static final int COLOR_INFO = 0xFFEEEEEE;
    private static final int COLOR_MUTED = 0xFFB0ADA8;

    private static final TimeControl.TimeCategory[] CATEGORIES = {
            TimeControl.TimeCategory.BULLET,
            TimeControl.TimeCategory.BLITZ,
            TimeControl.TimeCategory.RAPID
    };

    private enum HitType {
        TIME,
        SIDE,
        READY,
        CLOSE_X,
        CONFIRM_LEAVE,
        CONFIRM_BACK
    }

    private record Hitbox(int x, int y, int w, int h, HitType type, TimeControl time, Side side) {
    }

    private UUID opponentUuid;
    private String opponentName;
    private long serverRemainingMs;
    private long syncNanos;

    private TimeControl myTime;
    private Side mySide;
    private boolean myReady;
    private TimeControl opponentTime;
    private Side opponentSide;
    private boolean opponentReady;

    private boolean confirmExitOpen = false;
    private final List<Hitbox> hitboxes = new ArrayList<>();

    public ChessVoteScreen(VoteStateS2CPayload initialState) {
        super(Component.translatable("screen.twodchessmod.vote_title"));
        updateState(initialState);
    }

    public void updateState(VoteStateS2CPayload state) {
        this.opponentUuid = state.opponentUuid();
        this.opponentName = state.opponentName();
        this.serverRemainingMs = state.remainingMs();
        this.syncNanos = System.nanoTime();
        this.myTime = state.myTime();
        this.mySide = state.mySide();
        this.myReady = state.myReady();
        this.opponentTime = state.opponentTime();
        this.opponentSide = state.opponentSide();
        this.opponentReady = state.opponentReady();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.fill(0, 0, this.width, this.height, COLOR_BACKDROP);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.hitboxes.clear();

        int maxLabelW = 30;
        for (TimeControl tc : TimeControl.values()) {
            if (tc.isTimed()) {
                maxLabelW = Math.max(maxLabelW, this.font.width(Component.translatable(tc.getTranslationKey())));
            }
        }
        int cellW = Math.max(56, maxLabelW + 24);
        int gapX = 4;
        int gapY = 3;
        int pad = 10;

        int maxCols;
        if (this.width >= pad * 2 + 6 * cellW + 5 * gapX + 12) {
            maxCols = 6;
        } else if (this.width >= pad * 2 + 5 * cellW + 4 * gapX + 12) {
            maxCols = 5;
        } else {
            maxCols = 3;
            cellW = Math.max(46, Math.min(cellW, (this.width - 20 - pad * 2 - 2 * gapX) / 3));
        }

        int innerW = maxCols * cellW + (maxCols - 1) * gapX;
        int winW = pad * 2 + innerW;
        int btnH = 22;
        int headerH = 22;
        int catLabelH = this.font.lineHeight + 2;
        int secLabelH = this.font.lineHeight + 3;
        int sideBtnH = 24;
        int readyH = 20;

        int timeBlockH = secLabelH;
        for (int c = 0; c < CATEGORIES.length; c++) {
            int count = TimeControl.byCategory(CATEGORIES[c]).size();
            int rows = (count + maxCols - 1) / maxCols;
            timeBlockH += catLabelH + rows * btnH + Math.max(0, rows - 1) * gapY;
            if (c < CATEGORIES.length - 1) {
                timeBlockH += 4;
            }
        }

        int winH = headerH + 6 + timeBlockH + 7 + secLabelH + sideBtnH + 8 + readyH + 8;
        int wx = (this.width - winW) / 2;
        int wy = Math.max(4, (this.height - winH) / 2);

        // Внешняя рамка и фон окна
        guiGraphics.fill(wx - 1, wy - 1, wx + winW + 1, wy + winH + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(wx, wy, wx + winW, wy + winH, COLOR_PANEL_BG);

        // Шапка
        guiGraphics.fill(wx, wy, wx + winW, wy + headerH, COLOR_PANEL_DARK);
        guiGraphics.fill(wx, wy + headerH, wx + winW, wy + headerH + 1, COLOR_PANEL_BORDER);

        int closeSize = 14;
        int closeX = wx + winW - closeSize - 4;
        int closeY = wy + (headerH - closeSize) / 2;
        boolean hoverClose = !confirmExitOpen && isInside(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        guiGraphics.fill(closeX, closeY, closeX + closeSize, closeY + closeSize, hoverClose ? 0xFFE04B4B : 0xFFB83232);
        guiGraphics.drawString(
                this.font,
                "X",
                closeX + (closeSize - this.font.width("X")) / 2,
                closeY + (closeSize - this.font.lineHeight) / 2 + 1,
                0xFFFFFFFF,
                false
        );
        this.hitboxes.add(new Hitbox(closeX, closeY, closeSize, closeSize, HitType.CLOSE_X, null, null));

        // Заголовок по центру + таймер слева в шапке
        int remSec = getDisplayRemainingSeconds();
        Component timerComp = Component.translatable("gui.twodchessmod.vote_timer", remSec);
        int timerColor = remSec <= 5 ? 0xFFFF6B6B : 0xFF9CE359;
        guiGraphics.drawString(this.font, timerComp, wx + 8, wy + (headerH - this.font.lineHeight) / 2 + 1, timerColor, false);

        guiGraphics.drawString(
                this.font,
                this.title,
                wx + (winW - this.font.width(this.title)) / 2,
                wy + (headerH - this.font.lineHeight) / 2 + 1,
                COLOR_INFO,
                false
        );

        Minecraft mc = Minecraft.getInstance();
        ResourceLocation mySkin = mc.player != null
                ? resolvePlayerSkin(mc.player.getUUID(), mc.player.getScoreboardName())
                : DefaultPlayerSkin.getDefaultTexture();
        ResourceLocation oppSkin = resolvePlayerSkin(this.opponentUuid, this.opponentName);

        int curY = wy + headerH + 6;
        int contentX = wx + pad;

// Подзаголовок: Время игры (по центру)
        Component timeHeader = Component.translatable("gui.twodchessmod.vote_time_header");
        guiGraphics.drawString(this.font, timeHeader, contentX + (innerW - this.font.width(timeHeader)) / 2, curY, COLOR_INFO, false);
        curY += secLabelH;

        for (int c = 0; c < CATEGORIES.length; c++) {
            TimeControl.TimeCategory cat = CATEGORIES[c];
            Component catTitle = Component.translatable(cat.getTranslationKey());
            guiGraphics.drawString(this.font, catTitle, contentX + (innerW - this.font.width(catTitle)) / 2, curY, COLOR_MUTED, false);
            curY += catLabelH;

            List<TimeControl> list = TimeControl.byCategory(cat);
            int rows = (list.size() + maxCols - 1) / maxCols;
            for (int r = 0; r < rows; r++) {
                int rowStart = r * maxCols;
                int rowCount = Math.min(maxCols, list.size() - rowStart);
                int rowW = rowCount * cellW + Math.max(0, rowCount - 1) * gapX;
                int rowStartX = contentX + (innerW - rowW) / 2;
                int by = curY + r * (btnH + gapY);

                for (int col = 0; col < rowCount; col++) {
                    TimeControl tc = list.get(rowStart + col);
                    int bx = rowStartX + col * (cellW + gapX);

                    boolean selectedByMe = tc == myTime;
                    boolean selectedByOpp = tc == opponentTime;
                    boolean hovered = !confirmExitOpen && !myReady && isInside(mouseX, mouseY, bx, by, cellW, btnH);

                    int border = selectedByMe ? COLOR_ACTIVE_BORDER : (hovered ? 0xFF706D66 : COLOR_PANEL_BORDER);
                    int bg = selectedByMe ? (hovered ? 0xFF2F4529 : 0xFF263821) : (hovered ? 0xFF383632 : 0xFF2B2A27);
                    guiGraphics.fill(bx, by, bx + cellW, by + btnH, border);
                    guiGraphics.fill(bx + 1, by + 1, bx + cellW - 1, by + btnH - 1, bg);

                    Component label = Component.translatable(tc.getTranslationKey());
                    int lw = this.font.width(label);
                    int textY = (cellW >= lw + 24) ? (by + (btnH - this.font.lineHeight) / 2 + 1) : (by + 3);
                    guiGraphics.drawString(
                            this.font,
                            label,
                            bx + (cellW - lw) / 2,
                            textY,
                            selectedByMe ? 0xFFE6FFD2 : COLOR_INFO,
                            false
                    );

                    drawButtonHeads(guiGraphics, bx, by, cellW, btnH, selectedByMe ? mySkin : null, selectedByOpp ? oppSkin : null);
                    this.hitboxes.add(new Hitbox(bx, by, cellW, btnH, HitType.TIME, tc, null));
                }
            }
            curY += rows * btnH + Math.max(0, rows - 1) * gapY;
            if (c < CATEGORIES.length - 1) {
                curY += 4;
            }
        }

        curY += 7;
        // Подзаголовок: Стороны (по центру)
        Component sidesHeader = Component.translatable("gui.twodchessmod.vote_sides_header");
        guiGraphics.drawString(this.font, sidesHeader, contentX + (innerW - this.font.width(sidesHeader)) / 2, curY, COLOR_INFO, false);
        curY += secLabelH;

        int sideGap = 8;
        int sideW = (innerW - sideGap) / 2;
        renderSideButton(
                guiGraphics, contentX, curY, sideW, sideBtnH, Side.WHITE,
                Component.translatable("gui.twodchessmod.vote_side_white"),
                mouseX, mouseY, mySkin, oppSkin
        );
        renderSideButton(
                guiGraphics, contentX + sideW + sideGap, curY, innerW - sideW - sideGap, sideBtnH, Side.BLACK,
                Component.translatable("gui.twodchessmod.vote_side_black"),
                mouseX, mouseY, mySkin, oppSkin
        );
        curY += sideBtnH + 8;

        // Зелёная кнопка "Я готов"
        boolean canReady = !myReady && myTime != null && mySide != null;
        boolean hoverReady = !confirmExitOpen && canReady && isInside(mouseX, mouseY, contentX, curY, innerW, readyH);

        int readyBorder = myReady ? 0xFF4A6B36 : (canReady ? COLOR_ACTIVE_BORDER : COLOR_PANEL_BORDER);
        int readyBg = myReady ? 0xFF23301E : (canReady ? (hoverReady ? 0xFF4E8235 : 0xFF3E6B29) : 0xFF2A2926);
        int readyTextCol = myReady ? 0xFFB8DCA0 : (canReady ? 0xFFFFFFFF : COLOR_MUTED);
        Component readyText = Component.translatable(myReady ? "gui.twodchessmod.vote_waiting" : "gui.twodchessmod.vote_ready");

        guiGraphics.fill(contentX, curY, contentX + innerW, curY + readyH, readyBorder);
        guiGraphics.fill(contentX + 1, curY + 1, contentX + innerW - 1, curY + readyH - 1, readyBg);
        guiGraphics.drawString(
                this.font,
                readyText,
                contentX + (innerW - this.font.width(readyText)) / 2,
                curY + (readyH - this.font.lineHeight) / 2 + 1,
                readyTextCol,
                false
        );
        this.hitboxes.add(new Hitbox(contentX, curY, innerW, readyH, HitType.READY, null, null));

        if (opponentReady && !myReady) {
            Component oppReadyComp = Component.translatable("gui.twodchessmod.vote_opponent_ready", opponentName);
            guiGraphics.drawString(
                    this.font,
                    oppReadyComp,
                    wx + (winW - this.font.width(oppReadyComp)) / 2,
                    wy + winH + 4,
                    0xFF9CE359,
                    false
            );
        }

        if (confirmExitOpen) {
            renderConfirmExitDialog(guiGraphics, mouseX, mouseY);
        }
    }

    private void renderSideButton(
            GuiGraphics guiGraphics,
            int bx,
            int by,
            int bw,
            int bh,
            Side side,
            Component label,
            int mouseX,
            int mouseY,
            ResourceLocation mySkin,
            ResourceLocation oppSkin
    ) {
        boolean selectedByMe = mySide == side;
        boolean selectedByOpp = opponentSide == side;
        boolean hovered = !confirmExitOpen && !myReady && isInside(mouseX, mouseY, bx, by, bw, bh);

        int border = selectedByMe ? COLOR_ACTIVE_BORDER : (hovered ? 0xFF8A867E : COLOR_PANEL_BORDER);
        int bg;
        int textColor;
        if (side == Side.WHITE) {
            bg = hovered ? 0xFFF5F0E1 : 0xFFE5DFCE;
            textColor = 0xFF1E1D1A;
        } else {
            bg = hovered ? 0xFF282623 : 0xFF1A1917;
            textColor = 0xFFF2EFE9;
        }

        guiGraphics.fill(bx, by, bx + bw, by + bh, border);
        guiGraphics.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bg);
        if (selectedByMe) {
            guiGraphics.fill(bx + 1, by + 1, bx + bw - 1, by + 2, COLOR_ACTIVE_BORDER);
            guiGraphics.fill(bx + 1, by + bh - 2, bx + bw - 1, by + bh - 1, COLOR_ACTIVE_BORDER);
        }

        guiGraphics.drawString(
                this.font,
                label,
                bx + (bw - this.font.width(label)) / 2,
                by + 4,
                textColor,
                false
        );

        drawButtonHeads(guiGraphics, bx, by, bw, bh, selectedByMe ? mySkin : null, selectedByOpp ? oppSkin : null);
        this.hitboxes.add(new Hitbox(bx, by, bw, bh, HitType.SIDE, null, side));
    }

    private void drawButtonHeads(
            GuiGraphics guiGraphics,
            int bx,
            int by,
            int bw,
            int bh,
            ResourceLocation leftSkin,
            ResourceLocation rightSkin
    ) {
        if (leftSkin == null && rightSkin == null) {
            return;
        }
        int headSize = 10;
        int hy = by + bh - headSize - 2;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        if (leftSkin != null) {
            PlayerFaceRenderer.draw(guiGraphics, leftSkin, bx + 2, hy, headSize);
        }
        if (rightSkin != null) {
            PlayerFaceRenderer.draw(guiGraphics, rightSkin, bx + bw - headSize - 2, hy, headSize);
        }
        RenderSystem.disableBlend();
    }

    private void renderConfirmExitDialog(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 200.0f);
        guiGraphics.fill(0, 0, this.width, this.height, 0x99000000);

        int dw = Math.min(this.width - 20, 210);
        int dh = 66;
        int dx = (this.width - dw) / 2;
        int dy = (this.height - dh) / 2;

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, COLOR_PANEL_BG);

        Component title = Component.translatable("gui.twodchessmod.vote_exit_title");
        guiGraphics.drawString(
                this.font,
                title,
                dx + (dw - this.font.width(title)) / 2,
                dy + 12,
                COLOR_INFO,
                false
        );

        int btnW = (dw - 24) / 2;
        int btnH = 20;
        int btnY = dy + dh - btnH - 10;
        int leaveX = dx + 8;
        int backX = dx + dw - btnW - 8;

        boolean hoverLeave = isInside(mouseX, mouseY, leaveX, btnY, btnW, btnH);
        boolean hoverBack = isInside(mouseX, mouseY, backX, btnY, btnW, btnH);

        guiGraphics.fill(leaveX - 1, btnY - 1, leaveX + btnW + 1, btnY + btnH + 1, 0xFFE04B4B);
        guiGraphics.fill(leaveX, btnY, leaveX + btnW, btnY + btnH, hoverLeave ? 0xFF963232 : 0xFF7A2828);
        Component leaveTxt = Component.translatable("gui.twodchessmod.vote_exit_confirm");
        guiGraphics.drawString(this.font, leaveTxt, leaveX + (btnW - this.font.width(leaveTxt)) / 2, btnY + 6, 0xFFFFE6E6, false);

        guiGraphics.fill(backX - 1, btnY - 1, backX + btnW + 1, btnY + btnH + 1, hoverBack ? 0xFF6B6862 : COLOR_PANEL_BORDER);
        guiGraphics.fill(backX, btnY, backX + btnW, btnY + btnH, hoverBack ? 0xFF3E3B37 : 0xFF302E2B);
        Component backTxt = Component.translatable("gui.twodchessmod.vote_exit_back");
        guiGraphics.drawString(this.font, backTxt, backX + (btnW - this.font.width(backTxt)) / 2, btnY + 6, COLOR_INFO, false);

        this.hitboxes.add(new Hitbox(leaveX, btnY, btnW, btnH, HitType.CONFIRM_LEAVE, null, null));
        this.hitboxes.add(new Hitbox(backX, btnY, btnW, btnH, HitType.CONFIRM_BACK, null, null));
        guiGraphics.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (confirmExitOpen) {
            for (int i = hitboxes.size() - 1; i >= 0; i--) {
                Hitbox hit = hitboxes.get(i);
                if (hit.type == HitType.CONFIRM_LEAVE && isInside(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                    ClientPlayNetworking.send(new VoteCancelC2SPayload());
                    Minecraft.getInstance().setScreen(null);
                    return true;
                }
                if (hit.type == HitType.CONFIRM_BACK && isInside(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                    confirmExitOpen = false;
                    return true;
                }
            }
            return true;
        }

        for (Hitbox hit : hitboxes) {
            if (!isInside(mouseX, mouseY, hit.x, hit.y, hit.w, hit.h)) {
                continue;
            }
            switch (hit.type) {
                case CLOSE_X -> {
                    confirmExitOpen = true;
                    return true;
                }
                case TIME -> {
                    if (!myReady && hit.time != null && hit.time != myTime) {
                        myTime = hit.time;
                        ClientPlayNetworking.send(new VoteSelectC2SPayload(hit.time, null));
                    }
                    return true;
                }
                case SIDE -> {
                    if (!myReady && hit.side != null && hit.side != mySide) {
                        mySide = hit.side;
                        ClientPlayNetworking.send(new VoteSelectC2SPayload(null, hit.side));
                    }
                    return true;
                }
                case READY -> {
                    if (!myReady && myTime != null && mySide != null) {
                        myReady = true;
                        ClientPlayNetworking.send(new VoteReadyC2SPayload());
                    }
                    return true;
                }
                default -> {
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        if (confirmExitOpen) {
            confirmExitOpen = false;
            return;
        }
        confirmExitOpen = true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int getDisplayRemainingSeconds() {
        long elapsedMs = Math.max(0L, (System.nanoTime() - syncNanos) / 1_000_000L);
        long remMs = Math.max(0L, serverRemainingMs - elapsedMs);
        return (int) ((remMs + 999L) / 1000L);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static ResourceLocation resolvePlayerSkin(UUID uuid, String fallbackName) {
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
}