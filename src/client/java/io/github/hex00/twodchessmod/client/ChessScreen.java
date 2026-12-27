package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Side;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class ChessScreen extends Screen implements ChessMenuDropdowns.Actions {
    static final int COLOR_SURFACE_MAIN = 0xE6302E2B;
    static final int COLOR_PANEL_BG = 0xF2262522;
    static final int COLOR_PANEL_DARK = 0xF221201D;
    static final int COLOR_PANEL_BORDER = 0xFF3D3B38;
    static final int COLOR_ACTIVE_BORDER = 0xFF81B64C;
    static final int COLOR_INFO = 0xFFEEEEEE;
    static final int COLOR_MUTED = 0xFFB0ADA8;
    static final int COLOR_WARNING = 0xFFFF6B6B;

    static final int CARD_HEIGHT = 24;
    static final int CARD_GAP = 4;
    static final int STATUS_BAR_HEIGHT = 20;

    private enum LeftTab {
        NONE,
        MENU,
        PLAYERS
    }

    private enum PendingSurrenderAction {
        SELECT_MODE,
        SELECT_DIFFICULTY,
        SELECT_COLOR,
        SELECT_TIME_CONTROL,
        RESIGN,
        OFFER_DRAW
    }

    private static LeftTab lastLeftTab = null;

    private final ChessGameState gameState;
    private final ChessBoardPanel boardPanel = new ChessBoardPanel();
    private final ChessPlayersPanel playersPanel = new ChessPlayersPanel();
    private final ChessHistoryPanel historyPanel = new ChessHistoryPanel();
    private final ChessMenuDropdowns menuDropdowns = new ChessMenuDropdowns();

    private LeftTab leftTab = LeftTab.NONE;
    private int playersBoxH = 60;
    private long copyFeedbackUntilNanos = 0L;
    private long copyBlockedUntilNanos = 0L;

    private int columnTopY;
    private int statusBarY;
    private int menuX;
    private int menuY;
    private int menuWidth;
    private int menuBoxX;
    private int menuBoxY;
    private int menuBoxW;
    private int menuBoxH;

    private int drawBoxX;
    private int drawBoxY;
    private int drawBoxW;
    private int drawBoxH;

    private int historyX;
    private int historyY;
    private int historyWidth;
    private int historyHeight;

    private long lastSeenVersion = -1;
    private ChessGameState.GameMode lastSeenMode;

    private PendingSurrenderAction pendingSurrenderAction;
    private ChessGameState.GameMode pendingTargetMode;
    private BotDifficulty pendingTargetDifficulty;
    private Side pendingTargetSide;
    private TimeControl pendingTargetTimeControl;

    private Button menuToggleButton;
    private Button playersToggleButton;
    private Button settingsButton;
    private Button modeButton;
    private Button difficultyButton;
    private Button colorButton;
    private Button newGameButton;
    private Button flipButton;
    private Button undoButton;
    private Button copyMovesButton;
    private Button timeControlButton;
    private EditBox inviteNameBox;
    private Button inviteButton;
    private Button offerDrawButton;
    private Button resignButton;
    private Button leaveMatchButton;
    private Button leaveSpectateButton;
    private Button drawAcceptButton;
    private Button drawDeclineButton;

    public ChessScreen(ChessGameState gameState) {
        super(Component.translatable("screen.twodchessmod.title"));
        this.gameState = gameState;
    }

    @Override
    protected void init() {
        super.init();
        PieceTextures.reloadSizes();
        BotAvatars.reload();
        ChessHighlightTextures.ensureGenerated();
        this.boardPanel.cancelPromotion();
        this.boardPanel.cancelDrag();
        this.boardPanel.cancelRmbDraw();
        this.pendingSurrenderAction = null;
        this.pendingTargetMode = null;
        this.pendingTargetDifficulty = null;
        this.pendingTargetSide = null;
        this.pendingTargetTimeControl = null;
        this.menuDropdowns.close();
        this.gameState.onLocalScreenOpened();

        int topMargin = 8;
        int bottomMargin = 8;
        int minSideReserve = 132;
        int availableWidth = Math.max(96, this.width - minSideReserve * 2);

        int bottomCardGap = ChessConfig.get().getCoordinateMode() == ChessConfig.CoordinateMode.OUTSIDE ? 12 : CARD_GAP;
        int nonBoardVertical = (CARD_HEIGHT + CARD_GAP) + (CARD_HEIGHT + bottomCardGap) + 4 + STATUS_BAR_HEIGHT;
        int availableBoardHeight = Math.max(96, this.height - topMargin - bottomMargin - nonBoardVertical);
        int maxBoardSize = Math.max(96, Math.min(availableWidth, availableBoardHeight));

        int cellSize = Math.max(12, maxBoardSize / 8);
        int boardSize = cellSize * 8;

        int sideSpace = Math.max(120, (this.width - boardSize) / 2);
        int outerMargin = Math.max(10, Math.min(28, sideSpace / 8));
        int sideGap = Math.max(10, Math.min(18, sideSpace / 12));
        int targetPanelW = Math.max(118, sideSpace - sideGap - outerMargin);

        this.menuBoxW = Math.min(210, targetPanelW);
        this.menuWidth = this.menuBoxW - 10;
        this.historyWidth = Math.min(210, Math.max(96, targetPanelW));

        if (lastLeftTab != null) {
            this.leftTab = lastLeftTab;
        } else if (this.width >= 600) {
            this.leftTab = LeftTab.MENU;
            lastLeftTab = this.leftTab;
        }
        if (this.leftTab == LeftTab.PLAYERS) {
            this.gameState.requestPlayerList();
        }

        int totalColumnHeight = boardSize + nonBoardVertical;
        int boardX = (this.width - boardSize) / 2;
        this.columnTopY = topMargin + Math.max(0, (this.height - topMargin - bottomMargin - totalColumnHeight) / 2);
        int boardY = this.columnTopY + CARD_HEIGHT + CARD_GAP;
        this.statusBarY = boardY + boardSize + bottomCardGap + CARD_HEIGHT + 4;
        this.boardPanel.setBounds(cellSize, boardSize, boardX, boardY, this.statusBarY);

        this.menuBoxX = Math.max(6, boardX - sideGap - this.menuBoxW);
        this.menuBoxY = this.columnTopY;
        this.menuX = this.menuBoxX + 5;

        int topBtnH = 20;
        int topGap = 2;
        int settingsSize = 20;
        int remTopW = this.menuBoxW - settingsSize - topGap * 2;
        int menuBtnW = (remTopW - 1) / 2;
        int playersBtnW = remTopW - menuBtnW;

        this.menuToggleButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.tab_menu"), button -> {
                            this.leftTab = (this.leftTab == LeftTab.MENU) ? LeftTab.NONE : LeftTab.MENU;
                            lastLeftTab = this.leftTab;
                            this.menuDropdowns.close();
                            refreshWidgets();
                        })
                        .bounds(this.menuBoxX, this.menuBoxY, menuBtnW, topBtnH)
                        .build()
        );

        this.playersToggleButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.tab_players"), button -> {
                            this.leftTab = (this.leftTab == LeftTab.PLAYERS) ? LeftTab.NONE : LeftTab.PLAYERS;
                            lastLeftTab = this.leftTab;
                            this.menuDropdowns.close();
                            if (this.leftTab == LeftTab.PLAYERS) {
                                this.gameState.requestPlayerList();
                            }
                            refreshWidgets();
                        })
                        .bounds(this.menuBoxX + menuBtnW + topGap, this.menuBoxY, playersBtnW, topBtnH)
                        .build()
        );

        this.settingsButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> openConfigScreen())
                        .bounds(this.menuBoxX + this.menuBoxW - settingsSize, this.menuBoxY, settingsSize, topBtnH)
                        .build()
        );

        int buttonHeight = 18;
        int buttonGap = 4;
        int rowStep = buttonHeight + buttonGap;
        this.menuY = this.menuBoxY + topBtnH + 8;
        this.menuBoxH = (topBtnH + 8) + (buttonHeight * 7 + buttonGap * 6) + 10;

        this.historyX = boardX + boardSize + sideGap;
        this.historyY = this.columnTopY;
        this.historyHeight = totalColumnHeight;

        this.modeButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> this.menuDropdowns.toggleFromButton(ChessMenuDropdowns.DropdownKind.MODE))
                        .bounds(this.menuX, this.menuY, this.menuWidth, buttonHeight).build()
        );
        this.difficultyButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> this.menuDropdowns.toggleFromButton(ChessMenuDropdowns.DropdownKind.DIFFICULTY))
                        .bounds(this.menuX, this.menuY + rowStep, this.menuWidth, buttonHeight).build()
        );
        this.colorButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> this.menuDropdowns.toggleFromButton(ChessMenuDropdowns.DropdownKind.COLOR))
                        .bounds(this.menuX, this.menuY + rowStep * 2, this.menuWidth, buttonHeight).build()
        );
        this.newGameButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.new_game"), button -> {
                            this.gameState.resetLocal();
                            this.boardPanel.clearSelection();
                            this.boardPanel.clearAnnotations();
                            this.boardPanel.cancelPromotion();
                            this.boardPanel.cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 3, this.menuWidth, buttonHeight).build()
        );
        this.timeControlButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> this.menuDropdowns.toggleFromButton(ChessMenuDropdowns.DropdownKind.TIME_CONTROL))
                        .bounds(this.menuX, this.menuY + rowStep * 3, this.menuWidth, buttonHeight).build()
        );

        this.inviteNameBox = new EditBox(
                this.font, this.menuX, this.menuY + rowStep * 2, this.menuWidth, buttonHeight,
                Component.translatable("gui.twodchessmod.invite_placeholder")
        );
        this.inviteNameBox.setMaxLength(16);
        this.inviteNameBox.setHint(Component.translatable("gui.twodchessmod.invite_placeholder"));
        this.addRenderableWidget(this.inviteNameBox);

        this.inviteButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.invite_button"), button ->
                                this.gameState.sendInvite(this.inviteNameBox.getValue()))
                        .bounds(this.menuX, this.menuY + rowStep * 3, this.menuWidth, buttonHeight).build()
        );
        this.offerDrawButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> {
                            this.pendingSurrenderAction = PendingSurrenderAction.OFFER_DRAW;
                            this.menuDropdowns.close();
                            this.boardPanel.cancelDrag();
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 2, this.menuWidth, buttonHeight).build()
        );
        this.resignButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.resign"), button -> {
                            this.pendingSurrenderAction = PendingSurrenderAction.RESIGN;
                            this.menuDropdowns.close();
                            this.boardPanel.cancelDrag();
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 6, this.menuWidth, buttonHeight).build()
        );
        this.leaveMatchButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.leave_match"), button -> {
                            this.gameState.clearOnlineMatch();
                            this.boardPanel.clearSelection();
                            this.boardPanel.clearAnnotations();
                            this.boardPanel.cancelPromotion();
                            this.boardPanel.cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 3, this.menuWidth, buttonHeight).build()
        );
        this.leaveSpectateButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.leave_spectate"), button -> {
                            this.gameState.leaveSpectate();
                            this.boardPanel.clearSelection();
                            this.boardPanel.clearAnnotations();
                            this.boardPanel.cancelPromotion();
                            this.boardPanel.cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(this.menuX, this.menuY + rowStep, this.menuWidth, buttonHeight).build()
        );
        this.undoButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.undo"), button -> {
                            if (this.gameState.undoLocalMove()) {
                                this.boardPanel.clearSelection();
                                this.boardPanel.cancelPromotion();
                                this.boardPanel.cancelDrag();
                                refreshWidgets();
                            }
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 5, this.menuWidth, buttonHeight).build()
        );
        this.flipButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.flip"), button -> {
                            this.gameState.toggleManualFlip();
                            this.boardPanel.cancelDrag();
                        })
                        .bounds(this.menuX, this.menuY + rowStep * 7, this.menuWidth, buttonHeight).build()
        );
        this.copyMovesButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> {
                            if (this.gameState.canCopyMoves()) {
                                Minecraft.getInstance().keyboardHandler.setClipboard(this.gameState.buildPgn());
                                this.copyFeedbackUntilNanos = System.nanoTime() + 1_500_000_000L;
                            }
                        })
                        .bounds(this.historyX + 4, this.historyY + this.historyHeight - 22, this.historyWidth - 8, buttonHeight).build()
        );

        int halfGap = 4;
        int halfWidth = (this.menuWidth - halfGap) / 2;
        this.drawBoxX = this.menuBoxX;
        this.drawBoxW = this.menuBoxW;
        this.drawAcceptButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.draw_accept"), button -> {
                            this.gameState.respondToDrawOffer(true);
                            refreshWidgets();
                        })
                        .bounds(this.drawBoxX + 5, this.menuBoxY + 24, halfWidth, buttonHeight).build()
        );
        this.drawDeclineButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.draw_decline"), button -> {
                            this.gameState.respondToDrawOffer(false);
                            refreshWidgets();
                        })
                        .bounds(this.drawBoxX + 5 + halfWidth + halfGap, this.menuBoxY + 24, this.menuWidth - halfWidth - halfGap, buttonHeight).build()
        );

        this.lastSeenVersion = this.gameState.getStateVersion();
        this.lastSeenMode = this.gameState.getMode();
        this.historyPanel.resetLastSize(this.gameState.getMoveHistory().size());
        refreshWidgets();
    }

    private void openConfigScreen() {
        Minecraft client = Minecraft.getInstance();
        if (FabricLoader.getInstance().isModLoaded("cloth-config")) {
            client.setScreen(ChessConfigScreen.create(this));
        } else if (client.player != null) {
            client.player.displayClientMessage(Component.translatable("message.twodchessmod.install_cloth_config"), true);
        }
    }

    private void refreshWidgets() {
        boolean isMenu = this.leftTab == LeftTab.MENU;
        ChessGameState.GameMode mode = this.gameState.getMode();
        boolean isOnline = mode == ChessGameState.GameMode.ONLINE;
        boolean isBot = mode == ChessGameState.GameMode.VS_BOT;

        int topBtnH = 20, buttonHeight = 18, buttonGap = 4;
        int rowStep = buttonHeight + buttonGap;

        String modeKey = switch (mode) {
            case VS_BOT -> "gui.twodchessmod.mode_bot";
            case LOCAL -> "gui.twodchessmod.mode_local";
            case ONLINE -> "gui.twodchessmod.mode_online";
        };
        this.modeButton.visible = isMenu;
        this.modeButton.active = isMenu;
        this.modeButton.setMessage(Component.translatable(modeKey));

        this.difficultyButton.visible = isMenu && !isOnline;
        this.difficultyButton.active = isMenu && isBot;
        this.difficultyButton.setMessage(Component.translatable(
                "gui.twodchessmod.difficulty",
                Component.translatable(this.gameState.getDifficulty().getTranslationKey())
        ));

        this.colorButton.visible = isMenu && !isOnline;
        this.colorButton.active = isMenu && isBot;
        this.colorButton.setMessage(Component.translatable(
                this.gameState.getHumanSide() == Side.WHITE ? "gui.twodchessmod.color_white" : "gui.twodchessmod.color_black"
        ));

        boolean showLocalControls = isMenu && !isOnline;
        boolean onlineSupported = this.gameState.isOnlineSupportedOnServer();
        boolean matchActive = this.gameState.isOnlineMatchActive();
        boolean matchFinished = this.gameState.isOnlineMatchFinished();
        boolean isSpectating = this.gameState.isSpectating();
        boolean showLobbyControls = isMenu && isOnline && !matchActive && onlineSupported;
        boolean showActiveOnline = isMenu && isOnline && matchActive && !matchFinished && !isSpectating;
        boolean showFinishedOnline = isMenu && isOnline && matchActive && matchFinished && !isSpectating;
        boolean showSpectateControls = isMenu && isOnline && matchActive && isSpectating;

        this.timeControlButton.visible = showLobbyControls || showLocalControls;
        this.timeControlButton.active = this.timeControlButton.visible;
        this.timeControlButton.setY(isOnline ? (this.menuY + rowStep) : (this.menuY + rowStep * 3));
        this.timeControlButton.setMessage(Component.translatable(
                "gui.twodchessmod.time_control",
                Component.translatable(this.gameState.getSelectedTimeControl().getTranslationKey())
        ));

        this.newGameButton.visible = showLocalControls;
        this.newGameButton.active = showLocalControls;
        this.newGameButton.setY(this.menuY + rowStep * 4);

        this.undoButton.visible = showLocalControls;
        this.undoButton.active = showLocalControls && this.gameState.canUndoLocalMove();
        this.undoButton.setY(this.menuY + rowStep * 5);

        this.inviteNameBox.setVisible(showLobbyControls);
        this.inviteNameBox.active = showLobbyControls;
        if (!showLobbyControls) {
            this.inviteNameBox.setFocused(false);
        }
        this.inviteButton.visible = showLobbyControls;
        this.inviteButton.active = showLobbyControls;

        this.offerDrawButton.visible = showActiveOnline;
        this.offerDrawButton.active = showActiveOnline && !this.gameState.isDrawOfferSent();
        this.offerDrawButton.setY(this.menuY + rowStep);
        this.offerDrawButton.setMessage(Component.translatable(
                this.gameState.isDrawOfferSent() ? "gui.twodchessmod.draw_offered" : "gui.twodchessmod.offer_draw"
        ));

        boolean canResignLocal = showLocalControls && this.gameState.isGameInProgress();
        this.resignButton.visible = showLocalControls || showActiveOnline;
        this.resignButton.active = showActiveOnline || canResignLocal;
        this.resignButton.setY(isOnline ? (this.menuY + rowStep * 2) : (this.menuY + rowStep * 6));

        this.leaveMatchButton.visible = showFinishedOnline;
        this.leaveMatchButton.active = showFinishedOnline;
        this.leaveMatchButton.setY(this.menuY + rowStep);

        this.leaveSpectateButton.visible = showSpectateControls;
        this.leaveSpectateButton.active = showSpectateControls;
        this.leaveSpectateButton.setY(this.menuY + rowStep);

        int rows;
        if (!isOnline) {
            rows = 8;
            this.flipButton.visible = isMenu;
            this.flipButton.active = isMenu;
            this.flipButton.setY(this.menuY + rowStep * 7);
        } else if (!matchActive) {
            rows = onlineSupported ? 5 : 2;
            this.flipButton.visible = isMenu;
            this.flipButton.active = isMenu;
            this.flipButton.setY(this.menuY + rowStep * (onlineSupported ? 4 : 1));
        } else if (isSpectating) {
            rows = 3;
            this.flipButton.visible = isMenu;
            this.flipButton.active = isMenu;
            this.flipButton.setY(this.menuY + rowStep * 2);
        } else if (!matchFinished) {
            rows = 4;
            this.flipButton.visible = isMenu;
            this.flipButton.active = isMenu;
            this.flipButton.setY(this.menuY + rowStep * 3);
        } else {
            rows = 3;
            this.flipButton.visible = isMenu;
            this.flipButton.active = isMenu;
            this.flipButton.setY(this.menuY + rowStep * 2);
        }
        this.menuBoxH = (topBtnH + 8) + (buttonHeight * rows + buttonGap * Math.max(0, rows - 1)) + 10;

        if (this.leftTab == LeftTab.PLAYERS) {
            this.playersBoxH = Math.max(70, (this.statusBarY + STATUS_BAR_HEIGHT) - (this.menuY - 5));
        }
        if (!isMenu) {
            this.menuDropdowns.close();
        }

        boolean showDrawOffer = isOnline && matchActive && !matchFinished && !isSpectating && this.gameState.hasIncomingDrawOffer();
        this.drawAcceptButton.visible = showDrawOffer;
        this.drawAcceptButton.active = showDrawOffer;
        this.drawDeclineButton.visible = showDrawOffer;
        this.drawDeclineButton.active = showDrawOffer;

        if (showDrawOffer) {
            Component offerTitle = Component.translatable("gui.twodchessmod.draw_offer_banner", this.gameState.getIncomingDrawOfferFrom());
            int textHeight = this.font.split(offerTitle, this.menuWidth).size() * (this.font.lineHeight + 1);
            this.drawBoxH = Math.max(44, 8 + textHeight + 22);
            int preferredY = switch (this.leftTab) {
                case MENU -> this.menuBoxY + this.menuBoxH + 6;
                case PLAYERS -> this.menuY - 5 + this.playersBoxH + 6;
                case NONE -> this.menuBoxY + 24;
            };
            this.drawBoxY = Math.max(4, Math.min(preferredY, this.height - this.drawBoxH - 6));

            int btnY = this.drawBoxY + this.drawBoxH - 22;
            int halfGap = 4;
            int halfWidth = (this.menuWidth - halfGap) / 2;
            this.drawAcceptButton.setPosition(this.menuX, btnY);
            this.drawAcceptButton.setWidth(halfWidth);
            this.drawDeclineButton.setPosition(this.menuX + halfWidth + halfGap, btnY);
            this.drawDeclineButton.setWidth(this.menuWidth - halfWidth - halfGap);
        }

        boolean copyLocked = isOnline && matchActive && !matchFinished;
        this.copyMovesButton.visible = true;
        this.copyMovesButton.active = !copyLocked;
        this.copyMovesButton.setTooltip(copyLocked
                ? Tooltip.create(Component.translatable("gui.twodchessmod.copy_moves_online_locked"))
                : null);
    }

    private void handleStateChanged() {
        this.lastSeenVersion = this.gameState.getStateVersion();
        if (this.lastSeenMode != this.gameState.getMode()) {
            this.lastSeenMode = this.gameState.getMode();
            this.boardPanel.clearAnnotations();
        }
        if (!this.gameState.isGameInProgress()) {
            this.pendingSurrenderAction = null;
        }
        this.boardPanel.onStateChanged(this.gameState);
        refreshWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.fill(0, 0, this.width, this.height, COLOR_SURFACE_MAIN);

        if (this.leftTab == LeftTab.MENU) {
            int containerTop = this.menuY - 5;
            int containerBottom = this.menuBoxY + this.menuBoxH;
            guiGraphics.fill(this.menuBoxX - 1, containerTop - 1, this.menuBoxX + this.menuBoxW + 1, containerBottom + 1, COLOR_PANEL_BORDER);
            guiGraphics.fill(this.menuBoxX, containerTop, this.menuBoxX + this.menuBoxW, containerBottom, COLOR_PANEL_BG);
        } else if (this.leftTab == LeftTab.PLAYERS) {
            int containerTop = this.menuY - 5;
            int containerBottom = containerTop + this.playersBoxH;
            guiGraphics.fill(this.menuBoxX - 1, containerTop - 1, this.menuBoxX + this.menuBoxW + 1, containerBottom + 1, COLOR_PANEL_BORDER);
            guiGraphics.fill(this.menuBoxX, containerTop, this.menuBoxX + this.menuBoxW, containerBottom, COLOR_PANEL_BG);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.gameState.tickClocks();
        this.menuDropdowns.updateHover(
                this.leftTab == LeftTab.MENU,
                this.pendingSurrenderAction != null || this.boardPanel.isPromotionOpen(),
                mouseX, mouseY, this.font, this.width, this.height, this
        );

        if (this.lastSeenVersion != this.gameState.getStateVersion()) {
            handleStateChanged();
        }
        this.historyPanel.syncSize(this.gameState.getMoveHistory(), this.boardPanel::clearAnnotations);

        if (this.drawAcceptButton.visible) {
            guiGraphics.fill(this.drawBoxX - 1, this.drawBoxY - 1, this.drawBoxX + this.drawBoxW + 1, this.drawBoxY + this.drawBoxH + 1, 0xFFD4A73A);
            guiGraphics.fill(this.drawBoxX, this.drawBoxY, this.drawBoxX + this.drawBoxW, this.drawBoxY + this.drawBoxH, COLOR_PANEL_BG);
        }

        boolean blockHoverUnderDropdown = this.menuDropdowns.isOpen()
                && this.menuDropdowns.isMouseOverOpenDropdown(mouseX, mouseY, this.font, this.width, this.height, this);

        this.copyMovesButton.setMessage(Component.translatable(
                System.nanoTime() < this.copyFeedbackUntilNanos ? "gui.twodchessmod.copied_moves" : "gui.twodchessmod.copy_moves"
        ));

        super.render(guiGraphics, blockHoverUnderDropdown ? -1 : mouseX, blockHoverUnderDropdown ? -1 : mouseY, partialTick);
        renderTopBarExtras(guiGraphics);

        if (this.drawAcceptButton.visible) {
            drawWrappedText(
                    guiGraphics, this.font,
                    Component.translatable("gui.twodchessmod.draw_offer_banner", this.gameState.getIncomingDrawOfferFrom()),
                    this.menuX, this.drawBoxY + 5, this.menuWidth, 0xFFFFF1C7
            );
        }

        if (this.leftTab == LeftTab.MENU) {
            renderLeftMenuInfo(guiGraphics);
        } else if (this.leftTab == LeftTab.PLAYERS) {
            this.playersPanel.render(
                    guiGraphics, this.font, this.gameState,
                    this.menuX, this.menuY, this.menuWidth, this.playersBoxH, mouseX, mouseY
            );
        }

        this.boardPanel.renderBoardAndCards(guiGraphics, this.font, this.gameState, mouseX, mouseY);
        this.historyPanel.render(
                guiGraphics, this.font, this.gameState,
                this.historyX, this.historyY, this.historyWidth, this.historyHeight,
                System.nanoTime() < this.copyBlockedUntilNanos
        );

        if (this.inviteButton.visible) {
            int cd = this.gameState.getInviteCooldownSeconds(this.inviteNameBox.getValue());
            this.inviteButton.active = cd <= 0;
            if (cd > 0 && mouseX >= this.inviteButton.getX() && mouseX < this.inviteButton.getX() + this.inviteButton.getWidth()
                    && mouseY >= this.inviteButton.getY() && mouseY < this.inviteButton.getY() + this.inviteButton.getHeight()) {
                Component tip = this.gameState.isTargetOnInviteCooldown(this.inviteNameBox.getValue())
                        ? Component.translatable("gui.twodchessmod.already_invited_tooltip", cd)
                        : Component.translatable("gui.twodchessmod.invite_cooldown_tooltip", cd);
                guiGraphics.renderTooltip(this.font, tip, mouseX, mouseY);
            }
        }

        this.menuDropdowns.render(guiGraphics, this.font, this.gameState, this.width, this.height, mouseX, mouseY, this);
        this.boardPanel.renderPromotionIfOpen(guiGraphics, this.font, mouseX, mouseY);

        if (this.pendingSurrenderAction != null) {
            renderSurrenderDialog(guiGraphics, mouseX, mouseY);
        }
    }

    private void renderLeftMenuInfo(GuiGraphics guiGraphics) {
        if (this.gameState.getMode() != ChessGameState.GameMode.ONLINE) {
            return;
        }
        if (!this.gameState.isOnlineSupportedOnServer()) {
            drawWrappedText(guiGraphics, this.font, Component.translatable("gui.twodchessmod.online_not_supported"),
                    this.menuX, this.menuY + 22, this.menuWidth, COLOR_WARNING);
            return;
        }
        int belowMenuY = this.drawAcceptButton.visible ? (this.drawBoxY + this.drawBoxH + 6) : (this.menuBoxY + this.menuBoxH + 6);
        if (!this.gameState.isOnlineMatchActive()) {
            belowMenuY = drawWrappedText(guiGraphics, this.font, Component.translatable("gui.twodchessmod.online_hint"),
                    this.menuX, belowMenuY, this.menuWidth, COLOR_MUTED) + 4;
        }
        Component notice = this.gameState.getOnlineNotice();
        if (notice != null) {
            drawWrappedText(guiGraphics, this.font, notice, this.menuX, belowMenuY, this.menuWidth, COLOR_WARNING);
        }
    }

    private void renderTopBarExtras(GuiGraphics guiGraphics) {
        if (this.leftTab == LeftTab.MENU) {
            guiGraphics.fill(this.menuToggleButton.getX(), this.menuToggleButton.getY() + this.menuToggleButton.getHeight() - 2,
                    this.menuToggleButton.getX() + this.menuToggleButton.getWidth(),
                    this.menuToggleButton.getY() + this.menuToggleButton.getHeight(), COLOR_ACTIVE_BORDER);
        } else if (this.leftTab == LeftTab.PLAYERS) {
            guiGraphics.fill(this.playersToggleButton.getX(), this.playersToggleButton.getY() + this.playersToggleButton.getHeight() - 2,
                    this.playersToggleButton.getX() + this.playersToggleButton.getWidth(),
                    this.playersToggleButton.getY() + this.playersToggleButton.getHeight(), COLOR_ACTIVE_BORDER);
        }

        if (this.settingsButton.visible) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            if (this.settingsButton.isHoveredOrFocused()) {
                RenderSystem.setShaderColor(1.0f, 1.0f, 0.85f, 1.0f);
            } else {
                RenderSystem.setShaderColor(0.82f, 0.82f, 0.82f, 1.0f);
            }
            guiGraphics.blit(ChessHighlightTextures.getSettingsGear(),
                    this.settingsButton.getX() + 2, this.settingsButton.getY() + 2, 0, 0, 16, 16, 16, 16);
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.disableBlend();
        }
    }

    private int[] getSurrenderDialogBounds() {
        int dialogW = Math.min(this.width - 20, 224);
        int dialogH = 74;
        int dialogX = (this.width - dialogW) / 2;
        int dialogY = (this.height - dialogH) / 2;
        int btnW = (dialogW - 24) / 2;
        int btnH = 20;
        int btnY = dialogY + dialogH - btnH - 10;
        return new int[]{dialogX, dialogY, dialogW, dialogH, dialogX + 8, dialogX + dialogW - btnW - 8, btnY, btnW, btnH};
    }

    private void renderSurrenderDialog(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.fill(0, 0, this.width, this.height, 0x88000000);
        int[] b = getSurrenderDialogBounds();
        int dx = b[0], dy = b[1], dw = b[2], dh = b[3], yesX = b[4], noX = b[5], btnY = b[6], btnW = b[7], btnH = b[8];

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, COLOR_PANEL_BG);

        boolean isDrawConfirm = this.pendingSurrenderAction == PendingSurrenderAction.OFFER_DRAW;
        drawWrappedCenteredText(
                guiGraphics,
                Component.translatable(isDrawConfirm ? "gui.twodchessmod.offer_draw_confirm_title" : "gui.twodchessmod.surrender_title"),
                dx + dw / 2, dy + 10, dw - 16, COLOR_INFO
        );

        boolean hoverYes = mouseX >= yesX && mouseX < yesX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
        boolean hoverNo = mouseX >= noX && mouseX < noX + btnW && mouseY >= btnY && mouseY < btnY + btnH;

        int yesBorder = isDrawConfirm ? COLOR_ACTIVE_BORDER : 0xFFE04B4B;
        int yesBg = isDrawConfirm ? (hoverYes ? 0xFF4E8235 : 0xFF3E6B29) : (hoverYes ? 0xFF963232 : 0xFF7A2828);
        guiGraphics.fill(yesX - 1, btnY - 1, yesX + btnW + 1, btnY + btnH + 1, yesBorder);
        guiGraphics.fill(yesX, btnY, yesX + btnW, btnY + btnH, yesBg);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(isDrawConfirm ? "gui.twodchessmod.offer_draw_confirm" : "gui.twodchessmod.surrender_confirm"),
                yesX + btnW / 2, btnY + (btnH - this.font.lineHeight) / 2,
                isDrawConfirm ? 0xFFFFFFFF : 0xFFFFE6E6
        );

        guiGraphics.fill(noX - 1, btnY - 1, noX + btnW + 1, btnY + btnH + 1, hoverNo ? 0xFF6B6862 : COLOR_PANEL_BORDER);
        guiGraphics.fill(noX, btnY, noX + btnW, btnY + btnH, hoverNo ? 0xFF3E3B37 : 0xFF302E2B);
        guiGraphics.drawCenteredString(
                this.font, Component.translatable("gui.twodchessmod.surrender_cancel"),
                noX + btnW / 2, btnY + (btnH - this.font.lineHeight) / 2, COLOR_INFO
        );
    }

    private void confirmSurrenderAction() {
        PendingSurrenderAction action = this.pendingSurrenderAction;
        this.pendingSurrenderAction = null;
        if (action == null) {
            return;
        }
        if (action == PendingSurrenderAction.OFFER_DRAW) {
            this.gameState.sendDrawOffer();
            this.boardPanel.cancelDrag();
            refreshWidgets();
            return;
        }

        this.gameState.surrenderCurrentGame();
        if (action == PendingSurrenderAction.SELECT_MODE && this.pendingTargetMode != null) {
            this.gameState.setMode(this.pendingTargetMode);
            this.pendingTargetMode = null;
        } else if (action == PendingSurrenderAction.SELECT_DIFFICULTY && this.pendingTargetDifficulty != null) {
            this.gameState.setDifficulty(this.pendingTargetDifficulty);
            this.pendingTargetDifficulty = null;
        } else if (action == PendingSurrenderAction.SELECT_COLOR && this.pendingTargetSide != null) {
            this.gameState.setHumanSide(this.pendingTargetSide);
            this.pendingTargetSide = null;
        } else if (action == PendingSurrenderAction.SELECT_TIME_CONTROL && this.pendingTargetTimeControl != null) {
            this.gameState.setSelectedTimeControl(this.pendingTargetTimeControl);
            this.pendingTargetTimeControl = null;
        }

        this.boardPanel.clearSelection();
        this.boardPanel.clearAnnotations();
        this.boardPanel.cancelPromotion();
        this.boardPanel.cancelDrag();
        refreshWidgets();
    }

    @Override
    public Button getAnchorButton(ChessMenuDropdowns.DropdownKind kind) {
        return switch (kind) {
            case MODE -> this.modeButton;
            case DIFFICULTY -> this.difficultyButton;
            case COLOR -> this.colorButton;
            case TIME_CONTROL -> this.timeControlButton;
            case NONE -> null;
        };
    }

    @Override
    public void onSelectMode(ChessGameState.GameMode chosen) {
        if (chosen == this.gameState.getMode()) {
            return;
        }
        if (this.gameState.isGameInProgress()) {
            this.pendingTargetMode = chosen;
            this.pendingSurrenderAction = PendingSurrenderAction.SELECT_MODE;
            this.boardPanel.cancelDrag();
        } else {
            if (this.gameState.isSpectating()) {
                this.gameState.leaveSpectate();
            }
            this.gameState.setMode(chosen);
            this.boardPanel.clearSelection();
            this.boardPanel.clearAnnotations();
            this.boardPanel.cancelPromotion();
            this.boardPanel.cancelDrag();
            refreshWidgets();
        }
    }

    @Override
    public void onSelectDifficulty(BotDifficulty chosen) {
        if (chosen == this.gameState.getDifficulty()) {
            return;
        }
        if (this.gameState.isGameInProgress()) {
            this.pendingTargetDifficulty = chosen;
            this.pendingSurrenderAction = PendingSurrenderAction.SELECT_DIFFICULTY;
            this.boardPanel.cancelDrag();
        } else {
            this.gameState.setDifficulty(chosen);
            refreshWidgets();
        }
    }

    @Override
    public void onSelectColor(Side chosen) {
        if (chosen == this.gameState.getHumanSide()) {
            return;
        }
        if (this.gameState.isGameInProgress()) {
            this.pendingTargetSide = chosen;
            this.pendingSurrenderAction = PendingSurrenderAction.SELECT_COLOR;
            this.boardPanel.cancelDrag();
        } else {
            this.gameState.setHumanSide(chosen);
            this.boardPanel.clearSelection();
            this.boardPanel.clearAnnotations();
            this.boardPanel.cancelPromotion();
            this.boardPanel.cancelDrag();
            refreshWidgets();
        }
    }

    @Override
    public void onSelectTimeControl(TimeControl chosen) {
        if (chosen == this.gameState.getSelectedTimeControl()) {
            return;
        }
        if (this.gameState.getMode() != ChessGameState.GameMode.ONLINE && this.gameState.isGameInProgress()) {
            this.pendingTargetTimeControl = chosen;
            this.pendingSurrenderAction = PendingSurrenderAction.SELECT_TIME_CONTROL;
            this.boardPanel.cancelDrag();
        } else {
            this.gameState.setSelectedTimeControl(chosen);
            refreshWidgets();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (this.pendingSurrenderAction != null) {
            if (button == 0) {
                int[] b = getSurrenderDialogBounds();
                if (mouseY >= b[6] && mouseY < b[6] + b[8]) {
                    if (mouseX >= b[4] && mouseX < b[4] + b[7]) {
                        confirmSurrenderAction();
                        return true;
                    }
                    if (mouseX >= b[5] && mouseX < b[5] + b[7]) {
                        this.pendingSurrenderAction = null;
                        this.pendingTargetMode = null;
                        this.pendingTargetDifficulty = null;
                        this.pendingTargetSide = null;
                        this.pendingTargetTimeControl = null;
                        return true;
                    }
                }
            }
            this.pendingSurrenderAction = null;
            return true;
        }

        if (this.boardPanel.isPromotionOpen()) {
            return this.boardPanel.handlePromotionClick(mouseX, mouseY, button, this.gameState);
        }
        if (button == 1) {
            return this.boardPanel.handleRightPress(mouseX, mouseY, this.gameState);
        }

        if (this.menuDropdowns.isOpen() && this.leftTab == LeftTab.MENU) {
            if (this.menuDropdowns.isMouseOverOpenDropdown(mouseX, mouseY, this.font, this.width, this.height, this)) {
                if (button == 0) {
                    this.menuDropdowns.handleClick(mouseX, mouseY, this.font, this.width, this.height, this);
                }
                return true;
            }
            Button anchor = getAnchorButton(this.menuDropdowns.getOpenKind());
            boolean onAnchor = anchor != null && anchor.visible && anchor.active
                    && mouseX >= anchor.getX() && mouseX < anchor.getX() + anchor.getWidth()
                    && mouseY >= anchor.getY() && mouseY < anchor.getY() + anchor.getHeight();
            if (!onAnchor) {
                this.menuDropdowns.close();
            }
        }

        if (button == 0 && this.copyMovesButton.visible && !this.copyMovesButton.active
                && mouseX >= this.copyMovesButton.getX() && mouseX < this.copyMovesButton.getX() + this.copyMovesButton.getWidth()
                && mouseY >= this.copyMovesButton.getY() && mouseY < this.copyMovesButton.getY() + this.copyMovesButton.getHeight()) {
            this.copyBlockedUntilNanos = System.nanoTime() + 3_000_000_000L;
            ChessSounds.playError();
            return true;
        }

        if (button == 0 && this.inviteButton.visible && !this.inviteButton.active
                && mouseX >= this.inviteButton.getX() && mouseX < this.inviteButton.getX() + this.inviteButton.getWidth()
                && mouseY >= this.inviteButton.getY() && mouseY < this.inviteButton.getY() + this.inviteButton.getHeight()) {
            ChessSounds.playError();
            return true;
        }

        if (this.leftTab == LeftTab.PLAYERS && button == 0
                && this.playersPanel.handleClick(mouseX, mouseY, this.gameState)) {
            return true;
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        return this.boardPanel.handleLeftBoardClick(mouseX, mouseY, this.gameState);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (this.pendingSurrenderAction != null) {
            return true;
        }
        if (this.boardPanel.handleMouseDragged(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (this.pendingSurrenderAction != null) {
            return true;
        }
        if (this.boardPanel.handleMouseReleased(mouseX, mouseY, button, this.gameState)) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.pendingSurrenderAction != null) {
            return true;
        }
        if (this.leftTab == LeftTab.PLAYERS && mouseX >= this.menuBoxX && mouseX <= this.menuBoxX + this.menuBoxW
                && mouseY >= this.menuY - 5 && mouseY <= this.menuY - 5 + this.playersBoxH) {
            this.playersPanel.handleScroll(scrollY);
            return true;
        }
        if (mouseX >= this.historyX && mouseX <= this.historyX + this.historyWidth
                && mouseY >= this.historyY && mouseY <= this.historyY + this.historyHeight) {
            this.historyPanel.handleScroll(scrollY);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.pendingSurrenderAction != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.pendingSurrenderAction = null;
            }
            return true;
        }
        if (this.boardPanel.isPromotionOpen() && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            this.boardPanel.cancelPromotion();
            this.boardPanel.clearSelection();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static int drawWrappedText(GuiGraphics guiGraphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = font.split(text, maxWidth);
        int currentY = y;
        for (FormattedCharSequence line : lines) {
            guiGraphics.drawString(font, line, x, currentY, color, false);
            currentY += font.lineHeight + 1;
        }
        return currentY;
    }

    private void drawWrappedCenteredText(GuiGraphics guiGraphics, Component text, int centerX, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = this.font.split(text, maxWidth);
        int currentY = y;
        for (FormattedCharSequence line : lines) {
            guiGraphics.drawCenteredString(this.font, line, centerX, currentY, color);
            currentY += this.font.lineHeight + 2;
        }
    }
}