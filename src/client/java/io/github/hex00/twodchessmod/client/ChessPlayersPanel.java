package io.github.hex00.twodchessmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hex00.twodchessmod.network.PlayerListSyncS2CPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ChessPlayersPanel {
    private enum PlayerFilter {
        ALL,
        MODDED,
        VANILLA
    }

    private enum PlayerActionType {
        INVITE,
        ACCEPT_INVITE,
        SPECTATE,
        TOGGLE_IGNORE
    }

    private record PlayerActionHitbox(
            int x, int y, int w, int h,
            String playerName,
            PlayerActionType action,
            boolean onCooldown
    ) {
    }

    private PlayerFilter playerFilter = PlayerFilter.ALL;
    private int scrollOffset = 0;
    private final List<PlayerActionHitbox> actionHitboxes = new ArrayList<>();
    private final int[] filterTabBounds = new int[12];

    public void render(
            GuiGraphics guiGraphics,
            Font font,
            ChessGameState gameState,
            int menuX,
            int menuY,
            int menuWidth,
            int playersBoxH,
            int mouseX,
            int mouseY
    ) {
        this.actionHitboxes.clear();
        int panelTop = menuY - 5;
        int panelBottom = panelTop + playersBoxH;

        if (!gameState.isOnlineSupportedOnServer()) {
            ChessScreen.drawWrappedText(
                    guiGraphics, font,
                    Component.translatable("gui.twodchessmod.online_not_supported"),
                    menuX, menuY + 2, menuWidth, ChessScreen.COLOR_WARNING
            );
            return;
        }

        int filterY = menuY;
        int filterH = 14;
        int gap = 2;
        int w0 = (menuWidth - gap * 2) / 4;
        int w1 = (menuWidth - gap * 2 - w0) / 2;
        int w2 = menuWidth - gap * 2 - w0 - w1;
        int[] xs = {menuX, menuX + w0 + gap, menuX + w0 + gap + w1 + gap};
        int[] ws = {w0, w1, w2};
        PlayerFilter[] filters = PlayerFilter.values();
        String[] filterKeys = {
                "gui.twodchessmod.filter_all",
                "gui.twodchessmod.filter_mod",
                "gui.twodchessmod.filter_vanilla"
        };

        this.filterTabBounds[6] = filterY;
        this.filterTabBounds[7] = filterH;
        for (int i = 0; i < 3; i++) {
            this.filterTabBounds[i * 2] = xs[i];
            this.filterTabBounds[i * 2 + 1] = ws[i];
            boolean active = this.playerFilter == filters[i];
            boolean hovered = mouseX >= xs[i] && mouseX < xs[i] + ws[i] && mouseY >= filterY && mouseY < filterY + filterH;
            guiGraphics.fill(xs[i], filterY, xs[i] + ws[i], filterY + filterH,
                    active ? 0xFF283822 : (hovered ? 0xFF383632 : ChessScreen.COLOR_PANEL_DARK));
            if (active) {
                guiGraphics.fill(xs[i], filterY + filterH - 1, xs[i] + ws[i], filterY + filterH, ChessScreen.COLOR_ACTIVE_BORDER);
            }
            String txt = Component.translatable(filterKeys[i]).getString();
            float scale = Math.min(1.0f, (float) (ws[i] - 4) / Math.max(1, font.width(txt)));
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(xs[i] + ws[i] * 0.5f, filterY + (filterH - font.lineHeight * scale) * 0.5f + 0.5f, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawCenteredString(font, txt, 0, 0, active ? 0xFFE6FFD2 : ChessScreen.COLOR_MUTED);
            guiGraphics.pose().popPose();
        }

        List<PlayerListSyncS2CPayload.PlayerEntry> filtered = getFilteredPlayers(gameState);
        int listTop = filterY + filterH + 5;
        int rowH = 26;
        int maxRows = Math.max(1, (panelBottom - 4 - listTop) / rowH);
        int maxScroll = Math.max(0, filtered.size() - maxRows);
        this.scrollOffset = Math.max(0, Math.min(this.scrollOffset, maxScroll));

        if (filtered.isEmpty()) {
            ChessScreen.drawWrappedText(guiGraphics, font, Component.translatable("gui.twodchessmod.players_empty"),
                    menuX, listTop, menuWidth, ChessScreen.COLOR_MUTED);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        UUID selfUuid = mc.player != null ? mc.player.getUUID() : null;
        PieceTextures.SpriteInfo pawnSprite = PieceThemeManager.getStaticWhitePawn();
        Component pendingTooltip = null;

        for (int i = 0; i < maxRows && (scrollOffset + i) < filtered.size(); i++) {
            PlayerListSyncS2CPayload.PlayerEntry entry = filtered.get(scrollOffset + i);
            int ry = listTop + i * rowH;

            guiGraphics.fill(menuX, ry, menuX + menuWidth, ry + rowH - 2, ChessScreen.COLOR_PANEL_DARK);
            guiGraphics.fill(menuX, ry + rowH - 2, menuX + menuWidth, ry + rowH - 1, ChessScreen.COLOR_PANEL_BORDER);

            boolean isSelf = selfUuid != null && selfUuid.equals(entry.uuid());
            boolean ignored = !isSelf && ChessConfig.get().isPlayerIgnored(entry.name());
            boolean inGame = entry.status() == PlayerListSyncS2CPayload.ChessStatus.IN_GAME;

            Component statusComp = Component.translatable(ignored
                    ? "gui.twodchessmod.player_status_ignored"
                    : (!entry.hasMod()
                       ? "gui.twodchessmod.player_status_vanilla"
                       : (inGame ? "gui.twodchessmod.player_status_ingame" : "gui.twodchessmod.player_status_lobby")));
            int statusColor = ignored ? ChessScreen.COLOR_WARNING : (!entry.hasMod() ? 0xFF7D7A75 : (inGame ? 0xFFFFD54F : 0xFF9CE359));
            int statusW = font.width(statusComp);
            guiGraphics.drawString(font, statusComp, menuX + menuWidth - statusW - 3, ry + 3, statusColor, false);

            int nameX = menuX + 3;
            int pawnReserve = entry.hasMod() ? 11 : 0;
            int maxNameW = Math.max(18, menuWidth - statusW - 9 - pawnReserve);
            String displayName = font.plainSubstrByWidth(entry.name(), maxNameW);
            guiGraphics.drawString(font, displayName, nameX, ry + 3, entry.hasMod() ? ChessScreen.COLOR_INFO : ChessScreen.COLOR_MUTED, false);

            if (entry.hasMod() && pawnSprite != null && pawnSprite.width() > 0 && pawnSprite.height() > 0) {
                int iconX = nameX + font.width(displayName) + 2;
                int iconY = ry + 3;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                float sc = Math.min(8.0f / pawnSprite.width(), 8.0f / pawnSprite.height());
                int dw = Math.max(1, Math.round(pawnSprite.width() * sc));
                int dh = Math.max(1, Math.round(pawnSprite.height() * sc));
                guiGraphics.blit(pawnSprite.location(), iconX + (8 - dw) / 2, iconY + (8 - dh) / 2, 0, 0, dw, dh, dw, dh);
                RenderSystem.disableBlend();
            }

            if (!isSelf) {
                int btnH = 10;
                int btnY = ry + 13;

                Component igText = Component.translatable(ignored ? "gui.twodchessmod.action_unblock" : "gui.twodchessmod.action_ignore");
                int igW = Math.min(menuWidth / 2, font.width(igText) + 8);
                int igX = menuX + menuWidth - igW - 2;
                boolean igHov = mouseX >= igX && mouseX < igX + igW && mouseY >= btnY && mouseY < btnY + btnH;
                int igBorder = ignored ? 0xFF81B64C : 0xFFE04B4B;
                int igBg = ignored ? (igHov ? 0xFF33472B : 0xFF283822) : (igHov ? 0xFF7A2828 : 0xFF521D1D);
                guiGraphics.fill(igX, btnY, igX + igW, btnY + btnH, igBorder);
                guiGraphics.fill(igX + 1, btnY + 1, igX + igW - 1, btnY + btnH - 1, igBg);
                guiGraphics.drawCenteredString(font, igText, igX + igW / 2, btnY + 1, 0xFFFFFFFF);
                this.actionHitboxes.add(new PlayerActionHitbox(igX, btnY, igW, btnH, entry.name(), PlayerActionType.TOGGLE_IGNORE, false));

                if (entry.hasMod() && !ignored) {
                    boolean showWatch = inGame && !isSameActiveMatch(gameState, entry);
                    boolean showInvite = !inGame && (!gameState.isOnlineMatchActive() || gameState.isOnlineMatchFinished());
                    boolean hasIncomingInvite = showInvite && gameState.hasIncomingInviteFrom(entry.uuid(), entry.name());
                    if (showWatch || showInvite) {
                        int cd = (showInvite && !hasIncomingInvite) ? gameState.getInviteCooldownSeconds(entry.name()) : 0;
                        boolean onCooldown = showInvite && !hasIncomingInvite && cd > 0;
                        Component actText = Component.translatable(showWatch
                                ? "gui.twodchessmod.action_watch"
                                : (hasIncomingInvite ? "gui.twodchessmod.action_accept" : "gui.twodchessmod.action_invite"));
                        int maxActW = Math.max(24, igX - (menuX + 4));
                        int actW = Math.min(maxActW, font.width(actText) + 8);
                        int actX = menuX + 2;
                        boolean actHov = mouseX >= actX && mouseX < actX + actW && mouseY >= btnY && mouseY < btnY + btnH;

                        int actBg;
                        int actBorder;
                        int actTextCol = 0xFFFFFFFF;
                        if (onCooldown) {
                            actBg = 0xFF232220;
                            actBorder = 0xFF45433E;
                            actTextCol = 0xFF7D7A75;
                            if (actHov) {
                                pendingTooltip = gameState.isTargetOnInviteCooldown(entry.name())
                                        ? Component.translatable("gui.twodchessmod.already_invited_tooltip", cd)
                                        : Component.translatable("gui.twodchessmod.invite_cooldown_tooltip", cd);
                            }
                        } else if (hasIncomingInvite) {
                            actBg = actHov ? 0xFF3E7A38 : 0xFF2E5E2A;
                            actBorder = 0xFF7BE063;
                        } else {
                            actBg = showWatch ? (actHov ? 0xFF284766 : 0xFF1D3248) : (actHov ? 0xFF33472B : 0xFF283822);
                            actBorder = showWatch ? 0xFF4D94DB : ChessScreen.COLOR_ACTIVE_BORDER;
                        }

                        guiGraphics.fill(actX, btnY, actX + actW, btnY + btnH, actBorder);
                        guiGraphics.fill(actX + 1, btnY + 1, actX + actW - 1, btnY + btnH - 1, actBg);
                        guiGraphics.drawCenteredString(font, actText, actX + actW / 2, btnY + 1, actTextCol);

                        PlayerActionType actionType = showWatch
                                ? PlayerActionType.SPECTATE
                                : (hasIncomingInvite ? PlayerActionType.ACCEPT_INVITE : PlayerActionType.INVITE);
                        this.actionHitboxes.add(new PlayerActionHitbox(
                                actX, btnY, actW, btnH, entry.name(), actionType, onCooldown
                        ));
                    }
                }
            }
        }

        if (pendingTooltip != null) {
            guiGraphics.renderTooltip(font, pendingTooltip, mouseX, mouseY);
        }
    }

    public boolean handleClick(double mouseX, double mouseY, ChessGameState gameState) {
        int fy = this.filterTabBounds[6];
        int fh = this.filterTabBounds[7];
        if (mouseY >= fy && mouseY < fy + fh) {
            PlayerFilter[] filters = PlayerFilter.values();
            for (int i = 0; i < 3; i++) {
                int fx = this.filterTabBounds[i * 2];
                int fw = this.filterTabBounds[i * 2 + 1];
                if (mouseX >= fx && mouseX < fx + fw) {
                    this.playerFilter = filters[i];
                    this.scrollOffset = 0;
                    return true;
                }
            }
        }
        for (PlayerActionHitbox hit : this.actionHitboxes) {
            if (mouseX >= hit.x() && mouseX < hit.x() + hit.w()
                    && mouseY >= hit.y() && mouseY < hit.y() + hit.h()) {
                if (hit.onCooldown()) {
                    ChessSounds.playError();
                    return true;
                }
                switch (hit.action()) {
                    case SPECTATE -> gameState.requestSpectate(hit.playerName());
                    case INVITE -> gameState.sendInvite(hit.playerName());
                    case ACCEPT_INVITE -> gameState.acceptInvite(hit.playerName());
                    case TOGGLE_IGNORE -> {
                        ChessConfig.get().toggleIgnoredPlayer(hit.playerName());
                        TwoDChessModClient.sendPrivacySync();
                    }
                }
                return true;
            }
        }
        return false;
    }

    public void handleScroll(double scrollY) {
        if (scrollY > 0) {
            this.scrollOffset = Math.max(0, this.scrollOffset - 1);
        } else if (scrollY < 0) {
            this.scrollOffset++;
        }
    }

    private List<PlayerListSyncS2CPayload.PlayerEntry> getFilteredPlayers(ChessGameState gameState) {
        List<PlayerListSyncS2CPayload.PlayerEntry> all = gameState.getServerPlayers();
        if (this.playerFilter == PlayerFilter.ALL) {
            return all;
        }
        List<PlayerListSyncS2CPayload.PlayerEntry> out = new ArrayList<>();
        for (PlayerListSyncS2CPayload.PlayerEntry e : all) {
            if (this.playerFilter == PlayerFilter.MODDED && e.hasMod()) {
                out.add(e);
            } else if (this.playerFilter == PlayerFilter.VANILLA && !e.hasMod()) {
                out.add(e);
            }
        }
        return out;
    }

    private static boolean isSameActiveMatch(ChessGameState gameState, PlayerListSyncS2CPayload.PlayerEntry entry) {
        if (!gameState.isOnlineMatchActive() || gameState.isOnlineMatchFinished()) {
            return false;
        }
        if (gameState.isSpectating()) {
            UUID id = entry.uuid();
            return id.equals(gameState.getOnlineWhiteUuid()) || id.equals(gameState.getOnlineBlackUuid());
        }
        return entry.name().equalsIgnoreCase(gameState.getOnlineOpponentName());
    }
}