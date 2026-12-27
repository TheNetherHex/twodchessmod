package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.components.Tooltip;
import io.github.hex00.twodchessmod.network.PlayerListSyncS2CPayload;
import java.util.UUID;

import java.util.*;

public class ChessScreen extends Screen {
    private static final int COLOR_SURFACE_MAIN = 0xE6302E2B;
    private static final int COLOR_PANEL_BG = 0xF2262522;
    private static final int COLOR_PANEL_DARK = 0xF221201D;
    private static final int COLOR_PANEL_BORDER = 0xFF3D3B38;
    private static final int COLOR_ACTIVE_BORDER = 0xFF81B64C;

    private static final int COLOR_PREMOVE_SQUARE = 0x75E03C3C;
    private static final int COLOR_RMB_HIGHLIGHT = 0x88EB6150;
    private static final int COLOR_HOVER_BORDER = 0xC8FFFFFF;
    private static final int COLOR_INFO = 0xFFEEEEEE;
    private static final int COLOR_MUTED = 0xFFB0ADA8;
    private static final int COLOR_WARNING = 0xFFFF6B6B;
    private static final int COLOR_PROMO_BG = 0xF0EFEAD8;
    private static final int COLOR_PROMO_HOVER = 0x80F7EC59;

    private static final int CARD_HEIGHT = 24;
    private static final int CARD_GAP = 4;
    private static final int STATUS_BAR_HEIGHT = 20;
    private static final double DRAG_THRESHOLD_PX = 4.0;


    private static final PieceType[] PROMOTION_ORDER = {
            PieceType.QUEEN,
            PieceType.ROOK,
            PieceType.BISHOP,
            PieceType.KNIGHT
    };

    private static final Square[][] SQUARES = new Square[8][8];

    static {
        for (int file = 0; file < 8; file++) {
            for (int rank = 0; rank < 8; rank++) {
                String name = "" + (char) ('A' + file) + (char) ('1' + rank);
                SQUARES[file][rank] = Square.valueOf(name);
            }
        }
    }

    private record BoardArrow(Square from, Square to) {
    }

    private final ChessGameState gameState;

    private enum LeftTab {
        NONE,
        MENU,
        PLAYERS
    }

    private enum DropdownKind {
        NONE,
        MODE,
        DIFFICULTY,
        COLOR,
        TIME_CONTROL
    }

    private LeftTab leftTab = LeftTab.NONE;
    private DropdownKind openDropdown = DropdownKind.NONE;
    private DropdownKind suppressedDropdown = DropdownKind.NONE;
    private boolean suppressHoverAfterSelect = false;
    private int suppressHoverAtX = -1;
    private int suppressHoverAtY = -1;
    private int playersBoxH = 60;
    private long copyFeedbackUntilNanos = 0L;
    private long copyBlockedUntilNanos = 0L;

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

    private record PlayerActionHitbox(int x, int y, int w, int h, String playerName, PlayerActionType action) {
    }

    private PlayerFilter playerFilter = PlayerFilter.ALL;
    private int playersScrollOffset = 0;
    private final List<PlayerActionHitbox> playerActionHitboxes = new ArrayList<>();
    private final int[] filterTabBounds = new int[12];
    private Button leaveSpectateButton;

    private int cellSize;
    private int boardSize;
    private int boardX;
    private int boardY;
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

    private Square selectedSquare;
    private final Map<Square, List<Move>> legalTargets = new HashMap<>();
    private final Set<Square> premoveTargets = new HashSet<>();
    private boolean selectionIsPremove = false;
    private long lastSeenVersion = -1;
    private ChessGameState.GameMode lastSeenMode;

    // Drag & Drop (ЛКМ)
    private Square pressedSquare;
    private Piece pressedPiece = Piece.NONE;
    private double pressMouseX;
    private double pressMouseY;
    private boolean isDragging = false;
    private boolean dragClearedSelection = false;

    // Стрелки и подсветка клеток (ПКМ)
    private final List<BoardArrow> drawnArrows = new ArrayList<>();
    private final Set<Square> highlightedSquares = new HashSet<>();
    private Square rmbStartSquare;
    private boolean rmbDragging = false;

    // Превращение пешки
    private List<Move> pendingPromotionMoves;
    private Square pendingPremovePromoFrom;
    private Square pendingPremovePromoTo;
    private Side promotionSide = Side.WHITE;

    // Подтверждение сдачи при смене режима / сложности / контроля времени
    private enum PendingSurrenderAction {
        SELECT_MODE,
        SELECT_DIFFICULTY,
        SELECT_COLOR,
        SELECT_TIME_CONTROL,
        RESIGN,
        OFFER_DRAW
    }

    private PendingSurrenderAction pendingSurrenderAction;
    private ChessGameState.GameMode pendingTargetMode;
    private BotDifficulty pendingTargetDifficulty;
    private Side pendingTargetSide;
    private TimeControl pendingTargetTimeControl;
    private int historyScrollOffset = 0;
    private int lastHistorySize = 0;

    private Button menuToggleButton;
    private Button settingsButton;
    private Button modeButton;
    private Button difficultyButton;
    private Button colorButton;
    private Button newGameButton;
    private Button flipButton;
    private Button playersToggleButton;
    private Button undoButton;
    private Button copyMovesButton;

    private Button timeControlButton;
    private EditBox inviteNameBox;
    private Button inviteButton;
    private Button offerDrawButton;
    private Button resignButton;
    private Button leaveMatchButton;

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
        cancelPromotion();
        cancelDrag();
        cancelRmbDraw();
        this.pendingSurrenderAction = null;
        this.pendingTargetMode = null;
        this.pendingTargetDifficulty = null;
        this.pendingTargetSide = null;
        this.pendingTargetTimeControl = null;
        this.openDropdown = DropdownKind.NONE;
        this.suppressedDropdown = DropdownKind.NONE;
        gameState.onLocalScreenOpened();

        int topMargin = 8;
        int bottomMargin = 8;
        int sideGap = 10;

        this.menuWidth = Math.min(134, Math.max(108, this.width / 5));
        this.historyWidth = Math.min(126, Math.max(88, this.width / 5));

        int sideReserve = Math.max(this.menuWidth + 12, this.historyWidth) + sideGap + 10;
        int availableWidth = Math.max(96, this.width - sideReserve * 2);

        int bottomCardGap = ChessConfig.get().getCoordinateMode() == ChessConfig.CoordinateMode.OUTSIDE ? 12 : CARD_GAP;
        int nonBoardVertical = (CARD_HEIGHT + CARD_GAP) + (CARD_HEIGHT + bottomCardGap) + 4 + STATUS_BAR_HEIGHT;
        int availableBoardHeight = Math.max(96, this.height - topMargin - bottomMargin - nonBoardVertical);
        int maxBoardSize = Math.max(96, Math.min(availableWidth, availableBoardHeight));

        this.cellSize = Math.max(12, maxBoardSize / 8);
        this.boardSize = this.cellSize * 8;

        int totalColumnHeight = this.boardSize + nonBoardVertical;
        this.boardX = (this.width - this.boardSize) / 2;
        this.columnTopY = topMargin + Math.max(0, (this.height - topMargin - bottomMargin - totalColumnHeight) / 2);
        this.boardY = this.columnTopY + CARD_HEIGHT + CARD_GAP;
        this.statusBarY = this.boardY + this.boardSize + bottomCardGap + CARD_HEIGHT + 4;

        this.menuBoxW = this.menuWidth + 10;
        this.menuBoxX = Math.max(6, this.boardX - sideGap - this.menuBoxW);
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
                            this.openDropdown = DropdownKind.NONE;
                            this.suppressedDropdown = DropdownKind.NONE;
                            refreshWidgets();
                        })
                        .bounds(this.menuBoxX, this.menuBoxY, menuBtnW, topBtnH)
                        .build()
        );

        this.playersToggleButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.tab_players"), button -> {
                            this.leftTab = (this.leftTab == LeftTab.PLAYERS) ? LeftTab.NONE : LeftTab.PLAYERS;
                            this.openDropdown = DropdownKind.NONE;
                            this.suppressedDropdown = DropdownKind.NONE;
                            if (this.leftTab == LeftTab.PLAYERS) {
                                gameState.requestPlayerList();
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

        this.historyX = this.boardX + this.boardSize + sideGap;
        this.historyY = this.columnTopY;
        this.historyHeight = totalColumnHeight;

        this.modeButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> toggleDropdownFromButton(DropdownKind.MODE))
                        .bounds(menuX, menuY, menuWidth, buttonHeight)
                        .build()
        );

        this.difficultyButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> toggleDropdownFromButton(DropdownKind.DIFFICULTY))
                        .bounds(menuX, menuY + rowStep, menuWidth, buttonHeight)
                        .build()
        );

        this.colorButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> toggleDropdownFromButton(DropdownKind.COLOR))
                        .bounds(menuX, menuY + rowStep * 2, menuWidth, buttonHeight)
                        .build()
        );

        this.newGameButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.new_game"), button -> {
                            gameState.resetLocal();
                            clearSelection();
                            clearAnnotations();
                            cancelPromotion();
                            cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(menuX, menuY + rowStep * 3, menuWidth, buttonHeight)
                        .build()
        );

        this.timeControlButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> toggleDropdownFromButton(DropdownKind.TIME_CONTROL))
                        .bounds(menuX, menuY + rowStep * 3, menuWidth, buttonHeight)
                        .build()
        );

        this.inviteNameBox = new EditBox(
                this.font,
                menuX,
                menuY + rowStep * 2,
                menuWidth,
                buttonHeight,
                Component.translatable("gui.twodchessmod.invite_placeholder")
        );
        this.inviteNameBox.setMaxLength(16);
        this.inviteNameBox.setHint(Component.translatable("gui.twodchessmod.invite_placeholder"));
        this.addRenderableWidget(this.inviteNameBox);

        this.inviteButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.invite_button"), button ->
                                gameState.sendInvite(this.inviteNameBox.getValue()))
                        .bounds(menuX, menuY + rowStep * 3, menuWidth, buttonHeight)
                        .build()
        );

        this.offerDrawButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> {
                            this.pendingSurrenderAction = PendingSurrenderAction.OFFER_DRAW;
                            this.openDropdown = DropdownKind.NONE;
                            cancelDrag();
                        })
                        .bounds(menuX, menuY + rowStep * 2, menuWidth, buttonHeight)
                        .build()
        );

        this.resignButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.resign"), button -> {
                            this.pendingSurrenderAction = PendingSurrenderAction.RESIGN;
                            this.openDropdown = DropdownKind.NONE;
                            cancelDrag();
                        })
                        .bounds(menuX, menuY + rowStep * 6, menuWidth, buttonHeight)
                        .build()
        );

        this.leaveMatchButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.leave_match"), button -> {
                            gameState.clearOnlineMatch();
                            clearSelection();
                            clearAnnotations();
                            cancelPromotion();
                            cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(menuX, menuY + rowStep * 3, menuWidth, buttonHeight)
                        .build()
        );

        this.leaveSpectateButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.leave_spectate"), button -> {
                            gameState.leaveSpectate();
                            clearSelection();
                            clearAnnotations();
                            cancelPromotion();
                            cancelDrag();
                            refreshWidgets();
                        })
                        .bounds(menuX, menuY + rowStep, menuWidth, buttonHeight)
                        .build()
        );

        this.undoButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.undo"), button -> {
                            if (gameState.undoLocalMove()) {
                                clearSelection();
                                cancelPromotion();
                                cancelDrag();
                                refreshWidgets();
                            }
                        })
                        .bounds(menuX, menuY + rowStep * 5, menuWidth, buttonHeight)
                        .build()
        );

        int halfGap = 4;
        int halfWidth = (menuWidth - halfGap) / 2;
        this.flipButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.flip"), button -> {
                            gameState.toggleManualFlip();
                            cancelDrag();
                        })
                        .bounds(menuX, menuY + rowStep * 7, menuWidth, buttonHeight)
                        .build()
        );

        this.copyMovesButton = this.addRenderableWidget(
                Button.builder(Component.empty(), button -> {
                            if (gameState.canCopyMoves()) {
                                Minecraft.getInstance().keyboardHandler.setClipboard(gameState.buildPgn());
                                this.copyFeedbackUntilNanos = System.nanoTime() + 1_500_000_000L;
                            }
                        })
                        .bounds(this.historyX + 4, this.historyY + this.historyHeight - 22, this.historyWidth - 8, buttonHeight)
                        .build()
        );

        this.drawBoxX = this.menuBoxX;
        this.drawBoxW = this.menuBoxW;
        this.drawAcceptButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.draw_accept"), button -> {
                            gameState.respondToDrawOffer(true);
                            refreshWidgets();
                        })
                        .bounds(this.drawBoxX + 5, this.menuBoxY + 24, halfWidth, buttonHeight)
                        .build()
        );

        this.drawDeclineButton = this.addRenderableWidget(
                Button.builder(Component.translatable("gui.twodchessmod.draw_decline"), button -> {
                            gameState.respondToDrawOffer(false);
                            refreshWidgets();
                        })
                        .bounds(this.drawBoxX + 5 + halfWidth + halfGap, this.menuBoxY + 24, menuWidth - halfWidth - halfGap, buttonHeight)
                        .build()
        );

        this.lastSeenVersion = gameState.getStateVersion();
        this.lastSeenMode = gameState.getMode();
        this.lastHistorySize = gameState.getMoveHistory().size();
        refreshWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(guiGraphics, mouseX, mouseY, partialTick);
        guiGraphics.fill(0, 0, this.width, this.height, COLOR_SURFACE_MAIN);

        if (leftTab == LeftTab.MENU) {
            int containerTop = this.menuY - 5;
            int containerBottom = this.menuBoxY + this.menuBoxH;
            guiGraphics.fill(menuBoxX - 1, containerTop - 1, menuBoxX + menuBoxW + 1, containerBottom + 1, COLOR_PANEL_BORDER);
            guiGraphics.fill(menuBoxX, containerTop, menuBoxX + menuBoxW, containerBottom, COLOR_PANEL_BG);
        } else if (leftTab == LeftTab.PLAYERS) {
            int containerTop = this.menuY - 5;
            int containerBottom = containerTop + this.playersBoxH;
            guiGraphics.fill(menuBoxX - 1, containerTop - 1, menuBoxX + menuBoxW + 1, containerBottom + 1, COLOR_PANEL_BORDER);
            guiGraphics.fill(menuBoxX, containerTop, menuBoxX + menuBoxW, containerBottom, COLOR_PANEL_BG);
        }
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
        ChessGameState.GameMode mode = gameState.getMode();
        boolean isOnline = mode == ChessGameState.GameMode.ONLINE;
        boolean isBot = mode == ChessGameState.GameMode.VS_BOT;

        int topBtnH = 20;
        int buttonHeight = 18;
        int buttonGap = 4;
        int rowStep = buttonHeight + buttonGap;

        String modeKey = switch (mode) {
            case VS_BOT -> "gui.twodchessmod.mode_bot";
            case LOCAL -> "gui.twodchessmod.mode_local";
            case ONLINE -> "gui.twodchessmod.mode_online";
        };
        modeButton.visible = isMenu;
        modeButton.active = isMenu;
        modeButton.setMessage(Component.translatable(modeKey));

        difficultyButton.visible = isMenu && !isOnline;
        difficultyButton.active = isMenu && isBot;
        difficultyButton.setMessage(Component.translatable(
                "gui.twodchessmod.difficulty",
                Component.translatable(gameState.getDifficulty().getTranslationKey())
        ));

        colorButton.visible = isMenu && !isOnline;
        colorButton.active = isMenu && isBot;
        colorButton.setMessage(Component.translatable(
                gameState.getHumanSide() == Side.WHITE
                        ? "gui.twodchessmod.color_white"
                        : "gui.twodchessmod.color_black"
        ));

        boolean showLocalControls = isMenu && !isOnline;
        boolean onlineSupported = gameState.isOnlineSupportedOnServer();
        boolean matchActive = gameState.isOnlineMatchActive();
        boolean matchFinished = gameState.isOnlineMatchFinished();
        boolean isSpectating = gameState.isSpectating();
        boolean showLobbyControls = isMenu && isOnline && !matchActive && onlineSupported;
        boolean showActiveOnline = isMenu && isOnline && matchActive && !matchFinished && !isSpectating;
        boolean showFinishedOnline = isMenu && isOnline && matchActive && matchFinished && !isSpectating;
        boolean showSpectateControls = isMenu && isOnline && matchActive && isSpectating;

        timeControlButton.visible = showLobbyControls || showLocalControls;
        timeControlButton.active = timeControlButton.visible;
        timeControlButton.setY(isOnline ? (menuY + rowStep) : (menuY + rowStep * 3));
        timeControlButton.setMessage(Component.translatable(
                "gui.twodchessmod.time_control",
                Component.translatable(gameState.getSelectedTimeControl().getTranslationKey())
        ));

        newGameButton.visible = showLocalControls;
        newGameButton.active = showLocalControls;
        newGameButton.setY(menuY + rowStep * 4);

        undoButton.visible = showLocalControls;
        undoButton.active = showLocalControls && gameState.canUndoLocalMove();
        undoButton.setY(menuY + rowStep * 5);

        inviteNameBox.setVisible(showLobbyControls);
        inviteNameBox.active = showLobbyControls;
        if (!showLobbyControls) {
            inviteNameBox.setFocused(false);
        }
        inviteButton.visible = showLobbyControls;
        inviteButton.active = showLobbyControls;

        offerDrawButton.visible = showActiveOnline;
        offerDrawButton.active = showActiveOnline && !gameState.isDrawOfferSent();
        offerDrawButton.setY(menuY + rowStep);
        offerDrawButton.setMessage(Component.translatable(
                gameState.isDrawOfferSent()
                        ? "gui.twodchessmod.draw_offered"
                        : "gui.twodchessmod.offer_draw"
        ));

        boolean canResignLocal = showLocalControls && gameState.isGameInProgress();
        resignButton.visible = showLocalControls || showActiveOnline;
        resignButton.active = showActiveOnline || canResignLocal;
        resignButton.setY(isOnline ? (menuY + rowStep * 2) : (menuY + rowStep * 6));

        leaveMatchButton.visible = showFinishedOnline;
        leaveMatchButton.active = showFinishedOnline;
        leaveMatchButton.setY(menuY + rowStep);
        leaveSpectateButton.visible = showSpectateControls;
        leaveSpectateButton.active = showSpectateControls;
        leaveSpectateButton.setY(menuY + rowStep);

        int rows;
        if (!isOnline) {
            rows = 8;
            flipButton.visible = isMenu;
            flipButton.active = isMenu;
            flipButton.setY(menuY + rowStep * 7);
        } else if (!matchActive) {
            rows = onlineSupported ? 5 : 2;
            flipButton.visible = isMenu;
            flipButton.active = isMenu;
            flipButton.setY(menuY + rowStep * (onlineSupported ? 4 : 1));
        } else if (isSpectating) {
            rows = 3;
            flipButton.visible = isMenu;
            flipButton.active = isMenu;
            flipButton.setY(menuY + rowStep * 2);
        } else if (!matchFinished) {
            rows = 4;
            flipButton.visible = isMenu;
            flipButton.active = isMenu;
            flipButton.setY(menuY + rowStep * 3);
        } else {
            rows = 3;
            flipButton.visible = isMenu;
            flipButton.active = isMenu;
            flipButton.setY(menuY + rowStep * 2);
        }
        this.menuBoxH = (topBtnH + 8) + (buttonHeight * rows + buttonGap * Math.max(0, rows - 1)) + 10;

        if (this.leftTab == LeftTab.PLAYERS) {
            this.playersBoxH = Math.max(70, (this.statusBarY + STATUS_BAR_HEIGHT) - (this.menuY - 5));
        }

        if (!isMenu) {
            this.openDropdown = DropdownKind.NONE;
            this.suppressedDropdown = DropdownKind.NONE;
        }

        boolean showDrawOffer = isOnline && matchActive && !matchFinished && !isSpectating && gameState.hasIncomingDrawOffer();
        drawAcceptButton.visible = showDrawOffer;
        drawAcceptButton.active = showDrawOffer;
        drawDeclineButton.visible = showDrawOffer;
        drawDeclineButton.active = showDrawOffer;

        if (showDrawOffer) {
            Component offerTitle = Component.translatable(
                    "gui.twodchessmod.draw_offer_banner",
                    gameState.getIncomingDrawOfferFrom()
            );
            int textHeight = this.font.split(offerTitle, menuWidth).size() * (this.font.lineHeight + 1);
            this.drawBoxH = Math.max(44, 8 + textHeight + 22);
            int preferredY = switch (this.leftTab) {
                case MENU -> this.menuBoxY + this.menuBoxH + 6;
                case PLAYERS -> this.menuY - 5 + this.playersBoxH + 6;
                case NONE -> this.menuBoxY + 24;
            };
            this.drawBoxY = Math.max(4, Math.min(preferredY, this.height - this.drawBoxH - 6));

            int btnY = this.drawBoxY + this.drawBoxH - 22;
            int halfGap = 4;
            int halfWidth = (menuWidth - halfGap) / 2;
            drawAcceptButton.setPosition(menuX, btnY);
            drawAcceptButton.setWidth(halfWidth);
            drawDeclineButton.setPosition(menuX + halfWidth + halfGap, btnY);
            drawDeclineButton.setWidth(menuWidth - halfWidth - halfGap);
        }

        boolean copyLocked = isOnline && matchActive && !matchFinished;
        copyMovesButton.visible = true;
        copyMovesButton.active = !copyLocked;
        copyMovesButton.setTooltip(copyLocked
                ? Tooltip.create(Component.translatable("gui.twodchessmod.copy_moves_online_locked"))
                : null);
    }

    private void clearSelection() {
        this.selectedSquare = null;
        this.legalTargets.clear();
        this.premoveTargets.clear();
        this.selectionIsPremove = false;
    }

    private void clearAnnotations() {
        this.drawnArrows.clear();
        this.highlightedSquares.clear();
    }

    private void cancelDrag() {
        this.pressedSquare = null;
        this.pressedPiece = Piece.NONE;
        this.isDragging = false;
        this.dragClearedSelection = false;
    }

    private void cancelRmbDraw() {
        this.rmbStartSquare = null;
        this.rmbDragging = false;
    }

    private boolean isPromotionOpen() {
        return (pendingPromotionMoves != null && !pendingPromotionMoves.isEmpty())
                || (pendingPremovePromoFrom != null && pendingPremovePromoTo != null);
    }

    private void cancelPromotion() {
        this.pendingPromotionMoves = null;
        this.pendingPremovePromoFrom = null;
        this.pendingPremovePromoTo = null;
    }

    private void handleStateChanged() {
        this.lastSeenVersion = gameState.getStateVersion();
        if (this.lastSeenMode != gameState.getMode()) {
            this.lastSeenMode = gameState.getMode();
            clearAnnotations();
        }
        if (!gameState.isGameInProgress()) {
            this.pendingSurrenderAction = null;
        }
        cancelPromotion();

        if (gameState.isGameOver()) {
            clearSelection();
            cancelDrag();
            refreshWidgets();
            return;
        }

        boolean canMoveNow = gameState.isHumanTurn();
        boolean canPremove = !canMoveNow && gameState.canUsePremoves();

        if (isDragging && pressedSquare != null) {
            Piece kept = getSelectablePiece(pressedSquare, canPremove);
            if ((canMoveNow || canPremove) && kept != Piece.NONE) {
                this.pressedPiece = kept;
                rebuildTargetsForSquare(pressedSquare, canPremove);
            } else {
                cancelDrag();
                clearSelection();
            }
        } else if (selectedSquare != null) {
            Piece kept = getSelectablePiece(selectedSquare, canPremove);
            if ((canMoveNow || canPremove) && kept != Piece.NONE) {
                rebuildTargetsForSquare(selectedSquare, canPremove);
            } else {
                clearSelection();
            }
        }

        refreshWidgets();
    }

    private void rebuildTargetsForSquare(Square square, boolean canPremove) {
        this.selectedSquare = square;
        this.legalTargets.clear();
        this.premoveTargets.clear();
        this.selectionIsPremove = canPremove;

        if (canPremove) {
            this.premoveTargets.addAll(gameState.getPremoveTargetsFrom(square));
        } else {
            for (Move move : gameState.getLegalMoves()) {
                if (move.getFrom() == square) {
                    this.legalTargets.computeIfAbsent(move.getTo(), k -> new ArrayList<>()).add(move);
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        gameState.tickLocalClock();
        updateHoverDropdown(mouseX, mouseY);

        if (this.lastSeenVersion != gameState.getStateVersion()) {
            handleStateChanged();
        }

        List<String> history = gameState.getMoveHistory();
        if (history.size() != lastHistorySize) {
            if (history.isEmpty() && lastHistorySize > 0) {
                clearAnnotations();
            }
            this.lastHistorySize = history.size();
            this.historyScrollOffset = Integer.MAX_VALUE;
        }

        if (drawAcceptButton.visible) {
            guiGraphics.fill(drawBoxX - 1, drawBoxY - 1, drawBoxX + drawBoxW + 1, drawBoxY + drawBoxH + 1, 0xFFD4A73A);
            guiGraphics.fill(drawBoxX, drawBoxY, drawBoxX + drawBoxW, drawBoxY + drawBoxH, COLOR_PANEL_BG);
        }

        boolean blockHoverUnderDropdown = this.openDropdown != DropdownKind.NONE
                && isMouseOverOpenDropdown(mouseX, mouseY);

        boolean copiedActive = System.nanoTime() < this.copyFeedbackUntilNanos;
        this.copyMovesButton.setMessage(Component.translatable(
                copiedActive ? "gui.twodchessmod.copied_moves" : "gui.twodchessmod.copy_moves"
        ));

        super.render(guiGraphics, blockHoverUnderDropdown ? -1 : mouseX, blockHoverUnderDropdown ? -1 : mouseY, partialTick);

        if (inviteButton.visible) {
            int cd = gameState.getInviteCooldownSeconds(inviteNameBox.getValue());
            inviteButton.active = cd <= 0;
            if (cd > 0 && mouseX >= inviteButton.getX() && mouseX < inviteButton.getX() + inviteButton.getWidth()
                    && mouseY >= inviteButton.getY() && mouseY < inviteButton.getY() + inviteButton.getHeight()) {
                Component tip = gameState.isTargetOnInviteCooldown(inviteNameBox.getValue())
                        ? Component.translatable("gui.twodchessmod.already_invited_tooltip", cd)
                        : Component.translatable("gui.twodchessmod.invite_cooldown_tooltip", cd);
                guiGraphics.renderTooltip(this.font, tip, mouseX, mouseY);
            }
        }

        renderTopBarExtras(guiGraphics);

        if (drawAcceptButton.visible) {
            drawWrappedText(
                    guiGraphics,
                    Component.translatable("gui.twodchessmod.draw_offer_banner", gameState.getIncomingDrawOfferFrom()),
                    menuX,
                    drawBoxY + 5,
                    menuWidth,
                    0xFFFFF1C7
            );
        }

        if (leftTab == LeftTab.MENU) {
            renderLeftMenuInfo(guiGraphics);
        } else if (leftTab == LeftTab.PLAYERS) {
            renderPlayersPanel(guiGraphics, mouseX, mouseY);
        }


        CaptureSummary captureSummary = computeCaptureSummary(gameState.getBoard());
        Side bottomSide = gameState.shouldFlipBoard() ? Side.BLACK : Side.WHITE;
        Side topSide = bottomSide.flip();

        renderPlayerCard(guiGraphics, topSide, boardX, boardY - CARD_GAP - CARD_HEIGHT, boardSize, captureSummary);
        int bottomCardGap = ChessConfig.get().getCoordinateMode() == ChessConfig.CoordinateMode.OUTSIDE ? 12 : CARD_GAP;
        renderPlayerCard(guiGraphics, bottomSide, boardX, boardY + boardSize + bottomCardGap, boardSize, captureSummary);

        renderBoard(guiGraphics, mouseX, mouseY);
        renderCoordinates(guiGraphics);
        renderArrows(guiGraphics, mouseX, mouseY);
        renderHistoryPanel(guiGraphics);
        renderBottomStatusBanner(guiGraphics);

        if (isDragging && pressedPiece != Piece.NONE) {
            renderDraggedPiece(guiGraphics, mouseX, mouseY);
        }

        if (this.openDropdown != DropdownKind.NONE) {
            renderOpenDropdown(guiGraphics, mouseX, mouseY);
        }

        if (isPromotionOpen()) {
            renderPromotionOverlay(guiGraphics, mouseX, mouseY);
        }

        if (pendingSurrenderAction != null) {
            renderSurrenderDialog(guiGraphics, mouseX, mouseY);
        }
    }

    private record StatusBanner(Component text, int bgColor, int borderColor, int textColor) {
    }

    private StatusBanner resolveStatusBanner() {
        int normalBg = COLOR_PANEL_DARK;
        int normalBorder = COLOR_PANEL_BORDER;
        int normalText = COLOR_INFO;

        int checkBg = 0xF0681F1C;
        int checkBorder = 0xFFFF4D4D;
        int checkText = 0xFFFFE5E5;

        int winBg = 0xF01E4627;
        int winBorder = 0xFF81B64C;
        int winText = 0xFFE6FFD2;

        int loseBg = 0xF0521D1D;
        int loseBorder = 0xFFE04B4B;
        int loseText = 0xFFFFD6D6;

        int drawBg = 0xF04A3D1B;
        int drawBorder = 0xFFD4A73A;
        int drawText = 0xFFFFF1C7;

        int botBg = 0xF01D3248;
        int botBorder = 0xFF4D94DB;
        int botText = 0xFFD9EEFF;

        if (gameState.getMode() == ChessGameState.GameMode.ONLINE) {
            if (!gameState.isOnlineMatchActive()) {
                return new StatusBanner(Component.translatable("status.twodchessmod.online_lobby"), normalBg, normalBorder, normalText);
            }

            boolean spectating = gameState.isSpectating();
            String endStatus = gameState.getOnlineEndStatus();
            String winner = gameState.getOnlineWinnerSide();
            boolean playerWon = spectating
                    || (gameState.getOnlineMySide() == Side.WHITE && "WHITE".equals(winner))
                    || (gameState.getOnlineMySide() == Side.BLACK && "BLACK".equals(winner));

            if ("TIMEOUT".equals(endStatus)) {
                Component msg = Component.translatable("WHITE".equals(winner)
                        ? "status.twodchessmod.timeout_white"
                        : "status.twodchessmod.timeout_black");
                return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
            }
            if ("RESIGN".equals(endStatus)) {
                Component msg = Component.translatable("WHITE".equals(winner)
                        ? "status.twodchessmod.resign_white"
                        : "status.twodchessmod.resign_black");
                return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
            }
            if ("DISCONNECT".equals(endStatus)) {
                return new StatusBanner(Component.translatable("status.twodchessmod.disconnect_win"), winBg, winBorder, winText);
            }
            if ("CHECKMATE".equals(endStatus)) {
                Component msg = Component.translatable("WHITE".equals(winner)
                        ? "status.twodchessmod.checkmate_white"
                        : "status.twodchessmod.checkmate_black");
                return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
            }
            if ("DRAW_AGREED".equals(endStatus)) {
                return new StatusBanner(Component.translatable("status.twodchessmod.draw_agreed"), drawBg, drawBorder, drawText);
            }
            if ("STALEMATE".equals(endStatus) || "DRAW".equals(endStatus)) {
                return new StatusBanner(Component.translatable("status.twodchessmod.draw"), drawBg, drawBorder, drawText);
            }

            Board board = gameState.getBoard();
            if (spectating) {
                if (board.isKingAttacked()) {
                    Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                            ? "status.twodchessmod.turn_white_check"
                            : "status.twodchessmod.turn_black_check");
                    return new StatusBanner(msg, checkBg, checkBorder, checkText);
                }
                Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                        ? "status.twodchessmod.turn_white"
                        : "status.twodchessmod.turn_black");
                return new StatusBanner(msg, normalBg, normalBorder, normalText);
            }

            boolean myTurn = board.getSideToMove() == gameState.getOnlineMySide();
            if (board.isKingAttacked()) {
                return new StatusBanner(
                        Component.translatable(myTurn ? "status.twodchessmod.online_your_turn_check" : "status.twodchessmod.online_opponent_turn_check"),
                        checkBg, checkBorder, checkText
                );
            }
            return new StatusBanner(
                    Component.translatable(myTurn ? "status.twodchessmod.online_your_turn" : "status.twodchessmod.online_opponent_turn"),
                    normalBg, normalBorder, normalText
            );
        }

        if (gameState.isLocalResigned()) {
            Side winnerSide = gameState.getLocalResignedSide().flip();
            Component msg = Component.translatable(winnerSide == Side.WHITE
                    ? "status.twodchessmod.resign_white"
                    : "status.twodchessmod.resign_black");
            if (gameState.getMode() == ChessGameState.GameMode.VS_BOT) {
                return new StatusBanner(msg, loseBg, loseBorder, loseText);
            }
            return new StatusBanner(msg, winBg, winBorder, winText);
        }

        if (gameState.isLocalTimedOut()) {
            Side winnerSide = gameState.getLocalTimedOutSide().flip();
            Component msg = Component.translatable(winnerSide == Side.WHITE
                    ? "status.twodchessmod.timeout_white"
                    : "status.twodchessmod.timeout_black");
            if (gameState.getMode() == ChessGameState.GameMode.VS_BOT && winnerSide != gameState.getHumanSide()) {
                return new StatusBanner(msg, loseBg, loseBorder, loseText);
            }
            return new StatusBanner(msg, winBg, winBorder, winText);
        }

        Board board = gameState.getBoard();
        if (board.isMated()) {
            Side winnerSide = board.getSideToMove().flip();
            Component msg = Component.translatable(winnerSide == Side.WHITE
                    ? "status.twodchessmod.checkmate_white"
                    : "status.twodchessmod.checkmate_black");
            if (gameState.getMode() == ChessGameState.GameMode.VS_BOT && winnerSide != gameState.getHumanSide()) {
                return new StatusBanner(msg, loseBg, loseBorder, loseText);
            }
            return new StatusBanner(msg, winBg, winBorder, winText);
        }
        if (board.isStaleMate() || board.isDraw()) {
            return new StatusBanner(Component.translatable("status.twodchessmod.draw"), drawBg, drawBorder, drawText);
        }
        if (gameState.isBotThinking()) {
            return new StatusBanner(Component.translatable("status.twodchessmod.bot_thinking"), botBg, botBorder, botText);
        }
        if (board.isKingAttacked()) {
            Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                    ? "status.twodchessmod.turn_white_check"
                    : "status.twodchessmod.turn_black_check");
            return new StatusBanner(msg, checkBg, checkBorder, checkText);
        }

        Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                ? "status.twodchessmod.turn_white"
                : "status.twodchessmod.turn_black");
        return new StatusBanner(msg, normalBg, normalBorder, normalText);
    }

    private void renderBottomStatusBanner(GuiGraphics guiGraphics) {
        StatusBanner banner = resolveStatusBanner();
        int x = this.boardX;
        int y = this.statusBarY;
        int w = this.boardSize;
        int h = STATUS_BAR_HEIGHT;

        guiGraphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, banner.borderColor());
        guiGraphics.fill(x, y, x + w, y + h, banner.bgColor());

        int textY = y + (h - this.font.lineHeight) / 2;
        guiGraphics.drawCenteredString(this.font, banner.text(), x + w / 2, textY, banner.textColor());
    }

    private void renderLeftMenuInfo(GuiGraphics guiGraphics) {
        if (gameState.getMode() != ChessGameState.GameMode.ONLINE) {
            return;
        }


        if (!gameState.isOnlineSupportedOnServer()) {
            drawWrappedText(
                    guiGraphics,
                    Component.translatable("gui.twodchessmod.online_not_supported"),
                    menuX,
                    menuY + 22,
                    menuWidth,
                    COLOR_WARNING
            );
            return;
        }

        int belowMenuY = drawAcceptButton.visible
                ? (this.drawBoxY + this.drawBoxH + 6)
                : (this.menuBoxY + this.menuBoxH + 6);

        if (!gameState.isOnlineMatchActive()) {
            belowMenuY = drawWrappedText(
                    guiGraphics,
                    Component.translatable("gui.twodchessmod.online_hint"),
                    menuX,
                    belowMenuY,
                    menuWidth,
                    COLOR_MUTED
            ) + 4;
        }

        Component notice = gameState.getOnlineNotice();
        if (notice != null) {
            drawWrappedText(
                    guiGraphics,
                    notice,
                    menuX,
                    belowMenuY,
                    menuWidth,
                    COLOR_WARNING
            );
        }

        if (settingsButton.visible) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            if (settingsButton.isHoveredOrFocused()) {
                RenderSystem.setShaderColor(1.0f, 1.0f, 0.85f, 1.0f);
            } else {
                RenderSystem.setShaderColor(0.82f, 0.82f, 0.82f, 1.0f);
            }
            guiGraphics.blit(
                    ChessHighlightTextures.getSettingsGear(),
                    settingsButton.getX() + 2,
                    settingsButton.getY() + 2,
                    0, 0, 16, 16, 16, 16
            );
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.disableBlend();
        }
    }

    private void renderTopBarExtras(GuiGraphics guiGraphics) {
        if (leftTab == LeftTab.MENU) {
            guiGraphics.fill(menuToggleButton.getX(), menuToggleButton.getY() + menuToggleButton.getHeight() - 2,
                    menuToggleButton.getX() + menuToggleButton.getWidth(), menuToggleButton.getY() + menuToggleButton.getHeight(),
                    COLOR_ACTIVE_BORDER);
        } else if (leftTab == LeftTab.PLAYERS) {
            guiGraphics.fill(playersToggleButton.getX(), playersToggleButton.getY() + playersToggleButton.getHeight() - 2,
                    playersToggleButton.getX() + playersToggleButton.getWidth(), playersToggleButton.getY() + playersToggleButton.getHeight(),
                    COLOR_ACTIVE_BORDER);
        }

        if (settingsButton.visible) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            if (settingsButton.isHoveredOrFocused()) {
                RenderSystem.setShaderColor(1.0f, 1.0f, 0.85f, 1.0f);
            } else {
                RenderSystem.setShaderColor(0.82f, 0.82f, 0.82f, 1.0f);
            }
            guiGraphics.blit(
                    ChessHighlightTextures.getSettingsGear(),
                    settingsButton.getX() + 2,
                    settingsButton.getY() + 2,
                    0, 0, 16, 16, 16, 16
            );
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.disableBlend();
        }
    }

    private void renderPlayersPanel(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        this.playerActionHitboxes.clear();
        int panelTop = this.menuY - 5;
        int panelBottom = panelTop + this.playersBoxH;

        if (!gameState.isOnlineSupportedOnServer()) {
            drawWrappedText(
                    guiGraphics,
                    Component.translatable("gui.twodchessmod.online_not_supported"),
                    menuX,
                    this.menuY + 2,
                    menuWidth,
                    COLOR_WARNING
            );
            return;
        }

        // 3 кнопки фильтра сверху: Все / С модом / Без мода
        int filterY = this.menuY;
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
                    active ? 0xFF283822 : (hovered ? 0xFF383632 : COLOR_PANEL_DARK));
            if (active) {
                guiGraphics.fill(xs[i], filterY + filterH - 1, xs[i] + ws[i], filterY + filterH, COLOR_ACTIVE_BORDER);
            }
            String txt = Component.translatable(filterKeys[i]).getString();
            float scale = Math.min(1.0f, (float) (ws[i] - 4) / Math.max(1, this.font.width(txt)));
            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(xs[i] + ws[i] * 0.5f, filterY + (filterH - this.font.lineHeight * scale) * 0.5f + 0.5f, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawCenteredString(this.font, txt, 0, 0, active ? 0xFFE6FFD2 : COLOR_MUTED);
            guiGraphics.pose().popPose();
        }

        List<PlayerListSyncS2CPayload.PlayerEntry> filtered = getFilteredPlayers();
        int listTop = filterY + filterH + 5;
        int rowH = 26;
        int maxRows = Math.max(1, (panelBottom - 4 - listTop) / rowH);
        int maxScroll = Math.max(0, filtered.size() - maxRows);
        this.playersScrollOffset = Math.max(0, Math.min(this.playersScrollOffset, maxScroll));

        if (filtered.isEmpty()) {
            drawWrappedText(guiGraphics, Component.translatable("gui.twodchessmod.players_empty"), menuX, listTop, menuWidth, COLOR_MUTED);
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        UUID selfUuid = mc.player != null ? mc.player.getUUID() : null;
        PieceTextures.SpriteInfo pawnSprite = PieceThemeManager.getStaticWhitePawn();
        Component pendingPlayersTooltip = null;

        for (int i = 0; i < maxRows && (playersScrollOffset + i) < filtered.size(); i++) {
            PlayerListSyncS2CPayload.PlayerEntry entry = filtered.get(playersScrollOffset + i);
            int ry = listTop + i * rowH;

            guiGraphics.fill(menuX, ry, menuX + menuWidth, ry + rowH - 2, COLOR_PANEL_DARK);
            guiGraphics.fill(menuX, ry + rowH - 2, menuX + menuWidth, ry + rowH - 1, COLOR_PANEL_BORDER);

            boolean isSelf = selfUuid != null && selfUuid.equals(entry.uuid());
            boolean ignored = !isSelf && ChessConfig.get().isPlayerIgnored(entry.name());
            boolean inGame = entry.status() == PlayerListSyncS2CPayload.ChessStatus.IN_GAME;

            Component statusComp = Component.translatable(ignored
                    ? "gui.twodchessmod.player_status_ignored"
                    : (!entry.hasMod()
                       ? "gui.twodchessmod.player_status_vanilla"
                       : (inGame ? "gui.twodchessmod.player_status_ingame" : "gui.twodchessmod.player_status_lobby")));
            int statusColor = ignored ? COLOR_WARNING : (!entry.hasMod() ? 0xFF7D7A75 : (inGame ? 0xFFFFD54F : 0xFF9CE359));
            int statusW = this.font.width(statusComp);
            guiGraphics.drawString(this.font, statusComp, menuX + menuWidth - statusW - 3, ry + 3, statusColor, false);

            int nameX = menuX + 3;
            int pawnReserve = entry.hasMod() ? 11 : 0;
            int maxNameW = Math.max(18, menuWidth - statusW - 9 - pawnReserve);
            String displayName = this.font.plainSubstrByWidth(entry.name(), maxNameW);
            guiGraphics.drawString(this.font, displayName, nameX, ry + 3, entry.hasMod() ? COLOR_INFO : COLOR_MUTED, false);

            if (entry.hasMod() && pawnSprite != null && pawnSprite.width() > 0 && pawnSprite.height() > 0) {
                int iconX = nameX + this.font.width(displayName) + 2;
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

                // Кнопка Игнор / Разблок справа на 2-й строке
                Component igText = Component.translatable(ignored ? "gui.twodchessmod.action_unblock" : "gui.twodchessmod.action_ignore");
                int igW = Math.min(menuWidth / 2, this.font.width(igText) + 8);
                int igX = menuX + menuWidth - igW - 2;
                boolean igHov = mouseX >= igX && mouseX < igX + igW && mouseY >= btnY && mouseY < btnY + btnH;
                int igBorder = ignored ? 0xFF81B64C : 0xFFE04B4B;
                int igBg = ignored ? (igHov ? 0xFF33472B : 0xFF283822) : (igHov ? 0xFF7A2828 : 0xFF521D1D);
                guiGraphics.fill(igX, btnY, igX + igW, btnY + btnH, igBorder);
                guiGraphics.fill(igX + 1, btnY + 1, igX + igW - 1, btnY + btnH - 1, igBg);
                guiGraphics.drawCenteredString(this.font, igText, igX + igW / 2, btnY + 1, 0xFFFFFFFF);
                this.playerActionHitboxes.add(new PlayerActionHitbox(igX, btnY, igW, btnH, entry.name(), PlayerActionType.TOGGLE_IGNORE));

                // Кнопка Вызвать / Смотреть слева на 2-й строке
                if (entry.hasMod() && !ignored) {
                    boolean showWatch = inGame && !isSameActiveMatch(entry);
                    boolean showInvite = !inGame && (!gameState.isOnlineMatchActive() || gameState.isOnlineMatchFinished());
                    boolean hasIncomingInvite = showInvite && gameState.hasIncomingInviteFrom(entry.uuid(), entry.name());
                    if (showWatch || showInvite) {
                        int cd = (showInvite && !hasIncomingInvite) ? gameState.getInviteCooldownSeconds(entry.name()) : 0;
                        boolean onCooldown = showInvite && !hasIncomingInvite && cd > 0;
                        Component actText = Component.translatable(showWatch
                                ? "gui.twodchessmod.action_watch"
                                : (hasIncomingInvite ? "gui.twodchessmod.action_accept" : "gui.twodchessmod.action_invite"));
                        int maxActW = Math.max(24, igX - (menuX + 4));
                        int actW = Math.min(maxActW, this.font.width(actText) + 8);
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
                                pendingPlayersTooltip = gameState.isTargetOnInviteCooldown(entry.name())
                                        ? Component.translatable("gui.twodchessmod.already_invited_tooltip", cd)
                                        : Component.translatable("gui.twodchessmod.invite_cooldown_tooltip", cd);
                            }
                        } else if (hasIncomingInvite) {
                            actBg = actHov ? 0xFF3E7A38 : 0xFF2E5E2A;
                            actBorder = 0xFF7BE063;
                        } else {
                            actBg = showWatch ? (actHov ? 0xFF284766 : 0xFF1D3248) : (actHov ? 0xFF33472B : 0xFF283822);
                            actBorder = showWatch ? 0xFF4D94DB : COLOR_ACTIVE_BORDER;
                        }

                        guiGraphics.fill(actX, btnY, actX + actW, btnY + btnH, actBorder);
                        guiGraphics.fill(actX + 1, btnY + 1, actX + actW - 1, btnY + btnH - 1, actBg);
                        guiGraphics.drawCenteredString(this.font, actText, actX + actW / 2, btnY + 1, actTextCol);

                        if (!onCooldown) {
                            PlayerActionType actionType = showWatch
                                    ? PlayerActionType.SPECTATE
                                    : (hasIncomingInvite ? PlayerActionType.ACCEPT_INVITE : PlayerActionType.INVITE);
                            this.playerActionHitboxes.add(new PlayerActionHitbox(
                                    actX, btnY, actW, btnH, entry.name(), actionType
                            ));
                        }
                    }
                }
            }
        }
        if (pendingPlayersTooltip != null) {
            guiGraphics.renderTooltip(this.font, pendingPlayersTooltip, mouseX, mouseY);
        }
    }

    private List<PlayerListSyncS2CPayload.PlayerEntry> getFilteredPlayers() {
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

    private boolean isSameActiveMatch(PlayerListSyncS2CPayload.PlayerEntry entry) {
        if (!gameState.isOnlineMatchActive() || gameState.isOnlineMatchFinished()) {
            return false;
        }
        if (gameState.isSpectating()) {
            UUID id = entry.uuid();
            return id.equals(gameState.getOnlineWhiteUuid()) || id.equals(gameState.getOnlineBlackUuid());
        }
        return entry.name().equalsIgnoreCase(gameState.getOnlineOpponentName());
    }

    private void toggleDropdownFromButton(DropdownKind kind) {
        if (this.openDropdown == kind) {
            this.openDropdown = DropdownKind.NONE;
            this.suppressedDropdown = kind;
        } else {
            this.openDropdown = kind;
            this.suppressedDropdown = DropdownKind.NONE;
        }
    }

    private Button getDropdownAnchorButton(DropdownKind kind) {
        return switch (kind) {
            case MODE -> modeButton;
            case DIFFICULTY -> difficultyButton;
            case COLOR -> colorButton;
            case TIME_CONTROL -> timeControlButton;
            case NONE -> null;
        };
    }

    private int getDropdownItemCount(DropdownKind kind) {
        return switch (kind) {
            case MODE -> ChessGameState.GameMode.values().length;
            case DIFFICULTY -> BotDifficulty.values().length;
            case COLOR -> 2;
            case TIME_CONTROL -> TimeControl.values().length;
            case NONE -> 0;
        };
    }

    private int[] getDropdownBounds(DropdownKind kind) {
        Button anchor = getDropdownAnchorButton(kind);
        if (anchor == null) {
            return new int[]{0, 0, 0, 0, 14, 2};
        }
        if (kind == DropdownKind.TIME_CONTROL) {
            int[] dims = getTimeControlGridDimensions();
            int dw = Math.min(this.width - 8, dims[0]);
            int dh = dims[1];
            int rightX = anchor.getX() + anchor.getWidth();
            int dropX = (rightX + dw <= this.width - 4) ? rightX : Math.max(4, this.width - dw - 4);
            int dropY = Math.max(4, Math.min(anchor.getY(), this.height - dh - 4));
            return new int[]{dropX, dropY, dw, dh, 0, 0};
        }

        int itemH = 14;
        int pad = 2;
        int count = getDropdownItemCount(kind);
        int maxW = anchor.getWidth();

        switch (kind) {
            case MODE -> {
                for (ChessGameState.GameMode m : ChessGameState.GameMode.values()) {
                    maxW = Math.max(maxW, this.font.width(getModeOptionLabel(m)) + 16);
                }
            }
            case DIFFICULTY -> {
                for (BotDifficulty d : BotDifficulty.values()) {
                    int w = this.font.width(Component.translatable(d.getTranslationKey()))
                            + this.font.width(d.getEloLabel()) + 22;
                    maxW = Math.max(maxW, w);
                }
            }
            case COLOR -> {
                maxW = Math.max(maxW, this.font.width(Component.translatable("gui.twodchessmod.option_white")) + 16);
                maxW = Math.max(maxW, this.font.width(Component.translatable("gui.twodchessmod.option_black")) + 16);
            }
            default -> {
            }
        }

        int dropW = Math.min(this.width - 8, maxW);
        int rightX = anchor.getX() + anchor.getWidth();
        int dropX = (rightX + dropW <= this.width - 4) ? rightX : Math.max(4, this.width - dropW - 4);
        int dropH = count * itemH + pad * 2;
        int dropY = Math.max(4, Math.min(anchor.getY(), this.height - dropH - 4));
        return new int[]{dropX, dropY, dropW, dropH, itemH, pad};
    }

    private boolean isMouseOverOpenDropdown(double mouseX, double mouseY) {
        if (this.openDropdown == DropdownKind.NONE) {
            return false;
        }
        int[] drop = getDropdownBounds(this.openDropdown);
        return mouseX >= drop[0] && mouseX < drop[0] + drop[2]
                && mouseY >= drop[1] && mouseY < drop[1] + drop[3];
    }

    private void updateHoverDropdown(int mouseX, int mouseY) {
        if (leftTab != LeftTab.MENU || pendingSurrenderAction != null || isPromotionOpen()) {
            this.openDropdown = DropdownKind.NONE;
            this.suppressedDropdown = DropdownKind.NONE;
            this.suppressHoverAfterSelect = false;
            return;
        }

        if (this.suppressHoverAfterSelect) {
            if (Math.abs(mouseX - this.suppressHoverAtX) <= 2 && Math.abs(mouseY - this.suppressHoverAtY) <= 2) {
                return;
            }
            this.suppressHoverAfterSelect = false;
        }

        // Сначала защищаем уже открытый список: пока курсор внутри него или на его кнопке — ничего снизу не перехватывает наведение
        if (this.openDropdown != DropdownKind.NONE) {
            if (isMouseOverOpenDropdown(mouseX, mouseY)) {
                return;
            }
            Button currentAnchor = getDropdownAnchorButton(this.openDropdown);
            if (currentAnchor != null && currentAnchor.visible && currentAnchor.active
                    && mouseX >= currentAnchor.getX() && mouseX < currentAnchor.getX() + currentAnchor.getWidth()
                    && mouseY >= currentAnchor.getY() && mouseY < currentAnchor.getY() + currentAnchor.getHeight()) {
                if (this.openDropdown != this.suppressedDropdown) {
                    return;
                }
            }
        }

        DropdownKind hoveredBtn = DropdownKind.NONE;
        DropdownKind[] order = {DropdownKind.MODE, DropdownKind.DIFFICULTY, DropdownKind.COLOR, DropdownKind.TIME_CONTROL};
        for (DropdownKind kind : order) {
            Button btn = getDropdownAnchorButton(kind);
            if (btn != null && btn.visible && btn.active
                    && mouseX >= btn.getX() && mouseX < btn.getX() + btn.getWidth()
                    && mouseY >= btn.getY() && mouseY < btn.getY() + btn.getHeight()) {
                hoveredBtn = kind;
                break;
            }
        }

        if (hoveredBtn != DropdownKind.NONE) {
            if (hoveredBtn != this.suppressedDropdown) {
                this.openDropdown = hoveredBtn;
                this.suppressedDropdown = DropdownKind.NONE;
            }
            return;
        }

        this.suppressedDropdown = DropdownKind.NONE;
        this.openDropdown = DropdownKind.NONE;
    }

    private void handleDropdownClick(double mouseX, double mouseY) {
        DropdownKind kind = this.openDropdown;
        if (kind == DropdownKind.TIME_CONTROL) {
            handleTimeControlGridClick(mouseX, mouseY);
            return;
        }
        int[] drop = getDropdownBounds(kind);
        int idx = (int) ((mouseY - (drop[1] + drop[5])) / drop[4]);
        int count = getDropdownItemCount(kind);
        this.openDropdown = DropdownKind.NONE;
        this.suppressHoverAfterSelect = true;
        this.suppressHoverAtX = (int) mouseX;
        this.suppressHoverAtY = (int) mouseY;
        if (idx < 0 || idx >= count) {
            return;
        }

        switch (kind) {
            case MODE -> {
                ChessGameState.GameMode chosen = ChessGameState.GameMode.values()[idx];
                if (chosen != gameState.getMode()) {
                    if (gameState.isGameInProgress()) {
                        this.pendingTargetMode = chosen;
                        this.pendingSurrenderAction = PendingSurrenderAction.SELECT_MODE;
                        cancelDrag();
                    } else {
                        if (gameState.isSpectating()) {
                            gameState.leaveSpectate();
                        }
                        gameState.setMode(chosen);
                        clearSelection();
                        clearAnnotations();
                        cancelPromotion();
                        cancelDrag();
                        refreshWidgets();
                    }
                }
            }
            case DIFFICULTY -> {
                BotDifficulty chosen = BotDifficulty.values()[idx];
                if (chosen != gameState.getDifficulty()) {
                    if (gameState.isGameInProgress()) {
                        this.pendingTargetDifficulty = chosen;
                        this.pendingSurrenderAction = PendingSurrenderAction.SELECT_DIFFICULTY;
                        cancelDrag();
                    } else {
                        gameState.setDifficulty(chosen);
                        refreshWidgets();
                    }
                }
            }
            case COLOR -> {
                Side chosen = (idx == 0) ? Side.WHITE : Side.BLACK;
                if (chosen != gameState.getHumanSide()) {
                    if (gameState.isGameInProgress()) {
                        this.pendingTargetSide = chosen;
                        this.pendingSurrenderAction = PendingSurrenderAction.SELECT_COLOR;
                        cancelDrag();
                    } else {
                        gameState.setHumanSide(chosen);
                        clearSelection();
                        clearAnnotations();
                        cancelPromotion();
                        cancelDrag();
                        refreshWidgets();
                    }
                }
            }
            case TIME_CONTROL -> {
                TimeControl chosen = TimeControl.values()[idx];
                if (chosen != gameState.getSelectedTimeControl()) {
                    if (gameState.getMode() != ChessGameState.GameMode.ONLINE && gameState.isGameInProgress()) {
                        this.pendingTargetTimeControl = chosen;
                        this.pendingSurrenderAction = PendingSurrenderAction.SELECT_TIME_CONTROL;
                        cancelDrag();
                    } else {
                        gameState.setSelectedTimeControl(chosen);
                        refreshWidgets();
                    }
                }
            }
            default -> {
            }
        }
    }

    private void renderOpenDropdown(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        DropdownKind kind = this.openDropdown;
        if (kind == DropdownKind.TIME_CONTROL) {
            renderTimeControlGrid(guiGraphics, mouseX, mouseY);
            return;
        }
        int[] drop = getDropdownBounds(kind);
        int dx = drop[0], dy = drop[1], dw = drop[2], dh = drop[3], itemH = drop[4], pad = drop[5];
        int count = getDropdownItemCount(kind);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 300.0f);

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COLOR_ACTIVE_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, 0xFA1E1D1A);

        for (int i = 0; i < count; i++) {
            int iy = dy + pad + i * itemH;
            boolean hovered = mouseX >= dx && mouseX < dx + dw && mouseY >= iy && mouseY < iy + itemH;
            boolean selected = isDropdownItemSelected(kind, i);

            if (selected) {
                guiGraphics.fill(dx + 1, iy, dx + dw - 1, iy + itemH, hovered ? 0xFF33472B : 0xFF283822);
                guiGraphics.fill(dx + 1, iy, dx + 3, iy + itemH, COLOR_ACTIVE_BORDER);
            } else if (hovered) {
                guiGraphics.fill(dx + 1, iy, dx + dw - 1, iy + itemH, 0xFF383632);
            }

            int textY = iy + (itemH - this.font.lineHeight) / 2 + 1;
            if (kind == DropdownKind.DIFFICULTY) {
                BotDifficulty diff = BotDifficulty.values()[i];
                String elo = diff.getEloLabel();
                int eloW = this.font.width(elo);
                guiGraphics.drawString(this.font, Component.translatable(diff.getTranslationKey()), dx + 6, textY,
                        selected ? 0xFFE6FFD2 : COLOR_INFO, false);
                guiGraphics.drawString(this.font, elo, dx + dw - eloW - 5, textY,
                        selected ? 0xFF9CE359 : COLOR_MUTED, false);
            } else {
                Component label = getDropdownItemLabel(kind, i);
                guiGraphics.drawString(this.font, label, dx + 6, textY, selected ? 0xFFE6FFD2 : COLOR_INFO, false);
            }
        }

        guiGraphics.pose().popPose();
    }

    private record TimeGridSlot(int x, int y, int w, int h, TimeControl timeControl) {
    }

    private static final TimeControl.TimeCategory[] TIME_GRID_CATEGORIES = {
            TimeControl.TimeCategory.BULLET,
            TimeControl.TimeCategory.BLITZ,
            TimeControl.TimeCategory.RAPID
    };

    private int[] getTimeControlGridDimensions() {
        int pad = 6;
        int cols = 3;
        int cellGapX = 4;
        int cellGapY = 3;
        int btnH = 15;
        int headerH = this.font.lineHeight + 3;
        int catGap = 5;

        int maxCellW = 34;
        for (TimeControl tc : TimeControl.values()) {
            if (tc.isTimed()) {
                maxCellW = Math.max(maxCellW, this.font.width(Component.translatable(tc.getTranslationKey())) + 10);
            }
        }

        int minCatW = 0;
        for (TimeControl.TimeCategory cat : TIME_GRID_CATEGORIES) {
            minCatW = Math.max(minCatW, this.font.width(Component.translatable(cat.getTranslationKey())) + 6);
        }
        int unlimW = this.font.width(Component.translatable(TimeControl.UNLIMITED.getTranslationKey())) + 16;

        int gridInnerW = Math.max(cols * maxCellW + (cols - 1) * cellGapX, Math.max(minCatW, unlimW));
        int cellW = (gridInnerW - (cols - 1) * cellGapX) / cols;
        int actualInnerW = cols * cellW + (cols - 1) * cellGapX;
        int dw = pad * 2 + actualInnerW;

        int dh = pad * 2;
        for (int i = 0; i < TIME_GRID_CATEGORIES.length; i++) {
            int count = TimeControl.byCategory(TIME_GRID_CATEGORIES[i]).size();
            int rows = (count + cols - 1) / cols;
            dh += headerH + rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (i < TIME_GRID_CATEGORIES.length - 1) {
                dh += catGap;
            }
        }
        dh += catGap + btnH;

        return new int[]{dw, dh, pad, cols, cellW, btnH, cellGapX, cellGapY, headerH, catGap, actualInnerW};
    }

    private List<TimeGridSlot> buildTimeGridSlots(int dx, int dy, int[] dims) {
        int pad = dims[2];
        int cols = dims[3];
        int cellW = dims[4];
        int btnH = dims[5];
        int cellGapX = dims[6];
        int cellGapY = dims[7];
        int headerH = dims[8];
        int catGap = dims[9];
        int innerW = dims[10];

        List<TimeGridSlot> slots = new ArrayList<>(TimeControl.values().length);
        int curY = dy + pad;
        for (int c = 0; c < TIME_GRID_CATEGORIES.length; c++) {
            curY += headerH;
            List<TimeControl> list = TimeControl.byCategory(TIME_GRID_CATEGORIES[c]);
            int rows = (list.size() + cols - 1) / cols;
            for (int r = 0; r < rows; r++) {
                int rowStart = r * cols;
                int rowCount = Math.min(cols, list.size() - rowStart);
                int rowW = rowCount * cellW + Math.max(0, rowCount - 1) * cellGapX;
                int rowStartX = dx + pad + (innerW - rowW) / 2;
                int sy = curY + r * (btnH + cellGapY);
                for (int col = 0; col < rowCount; col++) {
                    slots.add(new TimeGridSlot(rowStartX + col * (cellW + cellGapX), sy, cellW, btnH, list.get(rowStart + col)));
                }
            }
            curY += rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (c < TIME_GRID_CATEGORIES.length - 1) {
                curY += catGap;
            }
        }
        curY += catGap;
        slots.add(new TimeGridSlot(dx + pad, curY, innerW, btnH, TimeControl.UNLIMITED));
        return slots;
    }

    private void handleTimeControlGridClick(double mouseX, double mouseY) {
        int[] drop = getDropdownBounds(DropdownKind.TIME_CONTROL);
        int[] dims = getTimeControlGridDimensions();
        List<TimeGridSlot> slots = buildTimeGridSlots(drop[0], drop[1], dims);

        TimeControl chosen = null;
        for (TimeGridSlot slot : slots) {
            if (mouseX >= slot.x() && mouseX < slot.x() + slot.w()
                    && mouseY >= slot.y() && mouseY < slot.y() + slot.h()) {
                chosen = slot.timeControl();
                break;
            }
        }

        this.openDropdown = DropdownKind.NONE;
        this.suppressHoverAfterSelect = true;
        this.suppressHoverAtX = (int) mouseX;
        this.suppressHoverAtY = (int) mouseY;

        if (chosen == null || chosen == gameState.getSelectedTimeControl()) {
            return;
        }

        if (gameState.getMode() != ChessGameState.GameMode.ONLINE && gameState.isGameInProgress()) {
            this.pendingTargetTimeControl = chosen;
            this.pendingSurrenderAction = PendingSurrenderAction.SELECT_TIME_CONTROL;
            cancelDrag();
        } else {
            gameState.setSelectedTimeControl(chosen);
            refreshWidgets();
        }
    }

    private void renderTimeControlGrid(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int[] drop = getDropdownBounds(DropdownKind.TIME_CONTROL);
        int[] dims = getTimeControlGridDimensions();
        int dx = drop[0], dy = drop[1], dw = drop[2], dh = drop[3];
        int pad = dims[2], cols = dims[3], btnH = dims[5], cellGapY = dims[7], headerH = dims[8], catGap = dims[9];
        List<TimeGridSlot> slots = buildTimeGridSlots(dx, dy, dims);

        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(0.0f, 0.0f, 300.0f);

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, 0xFA1E1D1A);

        int innerW = dims[10];
        int curY = dy + pad;
        for (int c = 0; c < TIME_GRID_CATEGORIES.length; c++) {
            TimeControl.TimeCategory cat = TIME_GRID_CATEGORIES[c];
            Component catTitle = Component.translatable(cat.getTranslationKey());
            guiGraphics.drawString(
                    this.font,
                    catTitle,
                    dx + pad + (innerW - this.font.width(catTitle)) / 2,
                    curY + 1,
                    COLOR_MUTED,
                    false
            );
            curY += headerH;
            int rows = (TimeControl.byCategory(cat).size() + cols - 1) / cols;
            curY += rows * btnH + Math.max(0, rows - 1) * cellGapY;
            if (c < TIME_GRID_CATEGORIES.length - 1) {
                curY += catGap;
            }
        }

        TimeControl current = gameState.getSelectedTimeControl();
        for (TimeGridSlot slot : slots) {
            boolean hovered = mouseX >= slot.x() && mouseX < slot.x() + slot.w()
                    && mouseY >= slot.y() && mouseY < slot.y() + slot.h();
            boolean selected = slot.timeControl() == current;

            int borderCol = selected ? COLOR_ACTIVE_BORDER : (hovered ? 0xFF706D66 : COLOR_PANEL_BORDER);
            int bgCol = selected ? (hovered ? 0xFF2F4529 : 0xFF263821) : (hovered ? 0xFF383632 : 0xFF282724);

            guiGraphics.fill(slot.x(), slot.y(), slot.x() + slot.w(), slot.y() + slot.h(), borderCol);
            guiGraphics.fill(slot.x() + 1, slot.y() + 1, slot.x() + slot.w() - 1, slot.y() + slot.h() - 1, bgCol);

            int textY = slot.y() + (slot.h() - this.font.lineHeight) / 2 + 1;
            int textCol = selected ? 0xFFE6FFD2 : (hovered ? 0xFFFFFFFF : COLOR_INFO);
            guiGraphics.drawCenteredString(
                    this.font,
                    Component.translatable(slot.timeControl().getTranslationKey()),
                    slot.x() + slot.w() / 2,
                    textY,
                    textCol
            );
        }

        guiGraphics.pose().popPose();
    }

private boolean isDropdownItemSelected(DropdownKind kind, int idx) {
    return switch (kind) {
        case MODE -> ChessGameState.GameMode.values()[idx] == gameState.getMode();
        case DIFFICULTY -> BotDifficulty.values()[idx] == gameState.getDifficulty();
        case COLOR -> ((idx == 0) ? Side.WHITE : Side.BLACK) == gameState.getHumanSide();
        case TIME_CONTROL -> TimeControl.values()[idx] == gameState.getSelectedTimeControl();
        case NONE -> false;
    };
}

private Component getDropdownItemLabel(DropdownKind kind, int idx) {
    return switch (kind) {
        case MODE -> getModeOptionLabel(ChessGameState.GameMode.values()[idx]);
        case COLOR -> Component.translatable(idx == 0 ? "gui.twodchessmod.option_white" : "gui.twodchessmod.option_black");
        case TIME_CONTROL -> Component.translatable(TimeControl.values()[idx].getTranslationKey());
        default -> Component.empty();
    };
}

private static Component getModeOptionLabel(ChessGameState.GameMode mode) {
    return Component.translatable(switch (mode) {
        case VS_BOT -> "gui.twodchessmod.option_mode_bot";
        case LOCAL -> "gui.twodchessmod.option_mode_local";
        case ONLINE -> "gui.twodchessmod.option_mode_online";
    });
}

    private void renderPlayerCard(
            GuiGraphics guiGraphics,
            Side side,
            int x,
            int y,
            int width,
            CaptureSummary summary
    ) {
        Board board = gameState.getBoard();
        boolean activeTurn = !gameState.isGameOver() && board.getSideToMove() == side;
        int borderColor = activeTurn ? COLOR_ACTIVE_BORDER : COLOR_PANEL_BORDER;

        guiGraphics.fill(x - 1, y - 1, x + width + 1, y + CARD_HEIGHT + 1, borderColor);
        guiGraphics.fill(x, y, x + width, y + CARD_HEIGHT, COLOR_PANEL_BG);

        int avatarSize = 18;
        int avatarX = x + 3;
        int avatarY = y + (CARD_HEIGHT - avatarSize) / 2;

        CardIdentity identity = resolveCardIdentity(side);
        if (identity.isBot()) {
            ResourceLocation botTex = BotAvatars.getIfAvailable(gameState.getDifficulty());
            if (botTex != null) {
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                guiGraphics.blit(botTex, avatarX, avatarY, 0, 0, avatarSize, avatarSize, avatarSize, avatarSize);
                RenderSystem.disableBlend();
            } else {
                drawBotAvatar(guiGraphics, avatarX, avatarY, avatarSize);
            }
        } else {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            PlayerFaceRenderer.draw(guiGraphics, identity.skinTexture(), avatarX, avatarY, avatarSize);
        }

        boolean showClock = gameState.getMode() == ChessGameState.GameMode.ONLINE
                ? gameState.isOnlineTimed()
                : gameState.isLocalTimed();
        int rightReserve = 10;
        if (showClock) {
            long remainingMs = gameState.getRemainingTimeMs(side);
            String clockStr = TimeControl.formatClock(remainingMs);
            int clockBoxW = Math.max(32, this.font.width(clockStr) + 10);
            int clockBoxH = CARD_HEIGHT - 6;
            int clockBoxX = x + width - clockBoxW - 3;
            int clockBoxY = y + 3;

            boolean lowTime = remainingMs >= 0L && remainingMs < 10_000L;
            int clockBg;
            int clockBorder;
            int clockText;
            if (activeTurn && lowTime) {
                clockBg = 0xFF5C1E1E;
                clockBorder = 0xFFE04B4B;
                clockText = 0xFFFFD6D6;
            } else if (activeTurn) {
                clockBg = 0xFF283822;
                clockBorder = COLOR_ACTIVE_BORDER;
                clockText = 0xFFFFFFFF;
            } else {
                clockBg = COLOR_PANEL_DARK;
                clockBorder = COLOR_PANEL_BORDER;
                clockText = lowTime ? 0xFFE57373 : COLOR_MUTED;
            }

            guiGraphics.fill(clockBoxX - 1, clockBoxY - 1, clockBoxX + clockBoxW + 1, clockBoxY + clockBoxH + 1, clockBorder);
            guiGraphics.fill(clockBoxX, clockBoxY, clockBoxX + clockBoxW, clockBoxY + clockBoxH, clockBg);
            guiGraphics.drawCenteredString(
                    this.font,
                    clockStr,
                    clockBoxX + clockBoxW / 2,
                    clockBoxY + (clockBoxH - this.font.lineHeight) / 2 + 1,
                    clockText
            );
            rightReserve = clockBoxW + 8;
        } else if (activeTurn) {
            int dotSize = 4;
            int dotX = x + width - dotSize - 4;
            int dotY = y + 4;
            guiGraphics.fill(dotX, dotY, dotX + dotSize, dotY + dotSize, COLOR_ACTIVE_BORDER);
        }

        int textX = avatarX + avatarSize + 5;
        int maxTextWidth = width - (textX - x) - rightReserve;
        String nameStr = this.font.plainSubstrByWidth(identity.displayName().getString(), Math.max(24, maxTextWidth));
        guiGraphics.drawString(this.font, nameStr, textX, y + 3, COLOR_INFO, false);

        List<Piece> capturedByThisSide = side == Side.WHITE ? summary.capturedBlack() : summary.capturedWhite();
        int advantage = side == Side.WHITE ? summary.whiteAdvantage() : -summary.whiteAdvantage();
        renderCardCapturedRow(guiGraphics, capturedByThisSide, advantage, textX, y + 13, maxTextWidth);
    }

    private record CardIdentity(Component displayName, boolean isBot, ResourceLocation skinTexture) {
    }

    private CardIdentity resolveCardIdentity(Side side) {
        Minecraft mc = Minecraft.getInstance();
        String localName = mc.player != null ? mc.player.getScoreboardName() : Component.translatable("gui.twodchessmod.player_you").getString();
        ChessGameState.GameMode mode = gameState.getMode();

        if (mode == ChessGameState.GameMode.VS_BOT) {
            if (side == gameState.getHumanSide()) {
                return new CardIdentity(Component.literal(localName), false, resolvePlayerSkin(localName, true));
            }
            BotDifficulty diff = gameState.getDifficulty();
            Component botName = Component.translatable(
                    "gui.twodchessmod.bot_name",
                    Component.translatable(diff.getTranslationKey()),
                    diff.getEloLabel()
            );
            return new CardIdentity(botName, true, DefaultPlayerSkin.getDefaultTexture());
        }

        if (mode == ChessGameState.GameMode.ONLINE) {
            if (!gameState.isOnlineMatchActive()) {
                if (side == Side.WHITE) {
                    return new CardIdentity(Component.literal(localName), false, resolvePlayerSkin(localName, true));
                }
                return new CardIdentity(Component.literal("—"), false, DefaultPlayerSkin.getDefaultTexture());
            }
            if (gameState.isSpectating()) {
                String name = (side == Side.WHITE) ? gameState.getOnlineWhiteName() : gameState.getOnlineBlackName();
                UUID uuid = (side == Side.WHITE) ? gameState.getOnlineWhiteUuid() : gameState.getOnlineBlackUuid();
                return new CardIdentity(Component.literal(name), false, resolvePlayerSkinByUuid(uuid, name));
            }
            if (side == gameState.getOnlineMySide()) {
                return new CardIdentity(Component.literal(localName), false, resolvePlayerSkin(localName, true));
            }
            String opp = gameState.getOnlineOpponentName();
            return new CardIdentity(Component.literal(opp), false, resolvePlayerSkin(opp, false));
        }

        if (side == Side.WHITE) {
            return new CardIdentity(Component.literal(localName), false, resolvePlayerSkin(localName, true));
        }
        return new CardIdentity(Component.translatable("gui.twodchessmod.player_two"), false, DefaultPlayerSkin.getDefaultTexture());
    }

    private static ResourceLocation resolvePlayerSkinByUuid(UUID uuid, String fallbackName) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection != null && uuid != null) {
            PlayerInfo info = connection.getPlayerInfo(uuid);
            if (info != null) {
                return info.getSkin().texture();
            }
        }
        return resolvePlayerSkin(fallbackName, false);
    }

    private static ResourceLocation resolvePlayerSkin(String playerName, boolean isLocalClient) {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        if (isLocalClient && mc.player != null) {
            if (connection != null) {
                PlayerInfo info = connection.getPlayerInfo(mc.player.getUUID());
                if (info != null) {
                    return info.getSkin().texture();
                }
            }
            return DefaultPlayerSkin.get(mc.player.getUUID()).texture();
        }

        if (connection != null && playerName != null && !playerName.isBlank()) {
            for (PlayerInfo info : connection.getOnlinePlayers()) {
                if (info.getProfile().getName().equalsIgnoreCase(playerName)) {
                    return info.getSkin().texture();
                }
            }
        }
        return DefaultPlayerSkin.getDefaultTexture();
    }

    private static void drawBotAvatar(GuiGraphics guiGraphics, int x, int y, int size) {
        guiGraphics.fill(x, y, x + size, y + size, COLOR_PANEL_DARK);
        guiGraphics.fill(x, y, x + size, y + 1, COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x, y + size - 1, x + size, y + size, COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x, y, x + 1, y + size, COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x + size - 1, y, x + size, y + size, COLOR_ACTIVE_BORDER);

        int cx = x + size / 2;
        guiGraphics.fill(cx - 1, y + 2, cx + 1, y + 4, COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x + 4, y + 5, x + size - 4, y + size - 4, 0xFF4B5565);
        guiGraphics.fill(x + 5, y + 7, x + 8, y + 10, 0xFF9CE359);
        guiGraphics.fill(x + size - 8, y + 7, x + size - 5, y + 10, 0xFF9CE359);
        guiGraphics.fill(x + 6, y + 12, x + size - 6, y + 13, 0xFFD0D8E2);
    }

    private void renderCardCapturedRow(
            GuiGraphics guiGraphics,
            List<Piece> capturedPieces,
            int advantage,
            int x,
            int y,
            int maxWidth
    ) {
        int iconBox = 9;
        int iconMax = 7;
        String advText = advantage > 0 ? ("+" + advantage) : "";
        int advWidth = advText.isEmpty() ? 0 : this.font.width(advText) + 3;

        int curX = x;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        for (Piece piece : capturedPieces) {
            if (curX + iconBox > x + maxWidth - advWidth) {
                break;
            }
            drawPieceFitted(guiGraphics, piece, curX, y, iconBox, iconMax);
            curX += iconBox;
        }
        RenderSystem.disableBlend();

        if (!advText.isEmpty()) {
            guiGraphics.drawString(this.font, advText, curX + 2, y, 0xFF9CE359, false);
        }
    }

    private int drawWrappedText(GuiGraphics guiGraphics, Component text, int x, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = this.font.split(text, maxWidth);
        int currentY = y;
        for (FormattedCharSequence line : lines) {
            guiGraphics.drawString(this.font, line, x, currentY, color, false);
            currentY += this.font.lineHeight + 1;
        }
        return currentY;
    }

    private static float getPieceScaleFactor(PieceType type) {
        return PieceThemeManager.getPieceScaleFactor(type, ChessConfig.get().getPieceScale());
    }

    private void renderBoard(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        BoardTheme theme = ChessConfig.get().getBoardTheme();
        Board board = gameState.getBoard();
        Move lastMove = gameState.getLastMove();
        Square checkedKingSquare = board.isKingAttacked()
                ? board.getKingSquare(board.getSideToMove())
                : Square.NONE;

        Set<Square> premoveSquares = new HashSet<>();
        for (ChessGameState.Premove premove : gameState.getPremoveQueue()) {
            premoveSquares.add(premove.from());
            premoveSquares.add(premove.to());
        }

        guiGraphics.fill(
                boardX - 1,
                boardY - 1,
                boardX + boardSize + 1,
                boardY + boardSize + 1,
                theme.getBorder()
        );

        for (int rank = 7; rank >= 0; rank--) {
            for (int file = 0; file < 8; file++) {
                Square square = SQUARES[file][rank];
                int x = getCellX(file);
                int y = getCellY(rank);

                boolean isLight = (file + rank) % 2 != 0;
                guiGraphics.fill(x, y, x + cellSize, y + cellSize, isLight ? theme.getLightSquare() : theme.getDarkSquare());

                if (ChessConfig.get().isShowLastMove() && lastMove != null
                        && (square == lastMove.getFrom() || square == lastMove.getTo())) {
                    guiGraphics.fill(x, y, x + cellSize, y + cellSize, theme.getLastMove());
                }

                if (premoveSquares.contains(square)) {
                    guiGraphics.fill(x, y, x + cellSize, y + cellSize, COLOR_PREMOVE_SQUARE);
                }

                if (highlightedSquares.contains(square)) {
                    guiGraphics.fill(x, y, x + cellSize, y + cellSize, COLOR_RMB_HIGHLIGHT);
                }

                if (square == selectedSquare) {
                    guiGraphics.fill(x, y, x + cellSize, y + cellSize, selectionIsPremove ? COLOR_PREMOVE_SQUARE : theme.getSelected());
                }
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        if (checkedKingSquare != Square.NONE) {
            int cx = getCellX(checkedKingSquare.getFile().ordinal());
            int cy = getCellY(checkedKingSquare.getRank().ordinal());
            guiGraphics.blit(ChessHighlightTextures.getCheckGlow(), cx, cy, 0, 0, cellSize, cellSize, cellSize, cellSize);
        }

        boolean usePreview = gameState.hasPremoves() || (gameState.getMode() == ChessGameState.GameMode.ONLINE && !gameState.isHumanTurn());
        Piece[][] displayPieces = usePreview ? gameState.getPreviewPieces() : null;
        ChessGameState.MoveAnimation anim = gameState.getActiveAnimation();

        for (int rank = 7; rank >= 0; rank--) {
            for (int file = 0; file < 8; file++) {
                Square square = SQUARES[file][rank];
                if (anim != null && square == anim.to()) {
                    continue;
                }
                Piece piece = displayPieces != null ? displayPieces[file][rank] : board.getPiece(square);
                if (piece == Piece.NONE) {
                    continue;
                }

                int x = getCellX(file);
                int y = getCellY(rank);
                int maxPieceSize = Math.max(6, Math.round(cellSize * getPieceScaleFactor(piece.getPieceType())));

                if (isDragging && square == pressedSquare) {
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 0.3f);
                    drawPieceFitted(guiGraphics, piece, x, y, cellSize, maxPieceSize);
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                } else {
                    drawPieceFitted(guiGraphics, piece, x, y, cellSize, maxPieceSize);
                }
            }
        }

        if (anim != null) {
            ChessConfig.AnimationStyle style = ChessConfig.get().getAnimationStyle();
            long duration = Math.max(1L, style.getDurationNanos());
            float rawT = (float) (System.nanoTime() - anim.startNanos()) / (float) duration;
            float t = Math.max(0.0f, Math.min(1.0f, rawT));
            float eased;
            if (style == ChessConfig.AnimationStyle.BOUNCY) {
                float c1 = 1.70158f;
                float c3 = c1 + 1.0f;
                float tm1 = t - 1.0f;
                eased = 1.0f + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
            } else {
                eased = 1.0f - (float) Math.pow(1.0f - t, 3.0);
            }

            int fromX = getCellX(anim.from().getFile().ordinal());
            int fromY = getCellY(anim.from().getRank().ordinal());
            int toX = getCellX(anim.to().getFile().ordinal());
            int toY = getCellY(anim.to().getRank().ordinal());

            int drawX = Math.round(fromX + (toX - fromX) * eased);
            int drawY = Math.round(fromY + (toY - fromY) * eased);
            int animMaxSize = Math.max(6, Math.round(cellSize * getPieceScaleFactor(anim.piece().getPieceType())));
            drawPieceFitted(guiGraphics, anim.piece(), drawX, drawY, cellSize, animMaxSize);
        }

        if (selectionIsPremove) {
            for (Square target : premoveTargets) {
                int x = getCellX(target.getFile().ordinal());
                int y = getCellY(target.getRank().ordinal());
                Piece targetPiece = displayPieces != null
                        ? displayPieces[target.getFile().ordinal()][target.getRank().ordinal()]
                        : board.getPiece(target);
                if (targetPiece == Piece.NONE) {
                    int dotSize = Math.max(6, Math.round(cellSize * 0.28f));
                    int offset = (cellSize - dotSize) / 2;
                    RenderSystem.setShaderColor(0.95f, 0.3f, 0.3f, 0.9f);
                    guiGraphics.blit(ChessHighlightTextures.getLegalDot(), x + offset, y + offset, 0, 0, dotSize, dotSize, dotSize, dotSize);
                } else {
                    RenderSystem.setShaderColor(0.95f, 0.3f, 0.3f, 0.95f);
                    guiGraphics.blit(ChessHighlightTextures.getCaptureRing(), x, y, 0, 0, cellSize, cellSize, cellSize, cellSize);
                }
            }
        } else if (ChessConfig.get().isShowLegalMoves()) {
            for (Square target : legalTargets.keySet()) {
                int x = getCellX(target.getFile().ordinal());
                int y = getCellY(target.getRank().ordinal());
                if (board.getPiece(target) == Piece.NONE) {
                    int dotSize = Math.max(6, Math.round(cellSize * 0.28f));
                    int offset = (cellSize - dotSize) / 2;
                    guiGraphics.blit(ChessHighlightTextures.getLegalDot(), x + offset, y + offset, 0, 0, dotSize, dotSize, dotSize, dotSize);
                } else {
                    guiGraphics.blit(ChessHighlightTextures.getCaptureRing(), x, y, 0, 0, cellSize, cellSize, cellSize, cellSize);
                }
            }
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();

        if (isDragging) {
            Square hoverSquare = getSquareAt(mouseX, mouseY);
            if (hoverSquare != null) {
                int hx = getCellX(hoverSquare.getFile().ordinal());
                int hy = getCellY(hoverSquare.getRank().ordinal());
                int t = Math.max(1, Math.min(2, cellSize / 12));
                guiGraphics.fill(hx, hy, hx + cellSize, hy + t, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx, hy + cellSize - t, hx + cellSize, hy + cellSize, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx, hy + t, hx + t, hy + cellSize - t, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx + cellSize - t, hy + t, hx + cellSize, hy + cellSize - t, COLOR_HOVER_BORDER);
            }
        }
    }

    private void renderArrows(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        if (drawnArrows.isEmpty() && !(rmbDragging && rmbStartSquare != null)) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (BoardArrow arrow : drawnArrows) {
            drawBoardArrow(guiGraphics, arrow.from(), arrow.to(), 1.0f, 0.67f, 0.0f, 0.80f);
        }

        if (rmbDragging && rmbStartSquare != null) {
            Square hover = getSquareAt(mouseX, mouseY);
            if (hover != null && hover != rmbStartSquare) {
                drawBoardArrow(guiGraphics, rmbStartSquare, hover, 1.0f, 0.67f, 0.0f, 0.55f);
            }
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private void drawBoardArrow(
            GuiGraphics guiGraphics,
            Square from,
            Square to,
            float r,
            float g,
            float b,
            float alpha
    ) {
        int fromFile = from.getFile().ordinal();
        int fromRank = from.getRank().ordinal();
        int toFile = to.getFile().ordinal();
        int toRank = to.getRank().ordinal();

        float x1 = getCellX(fromFile) + cellSize * 0.5f;
        float y1 = getCellY(fromRank) + cellSize * 0.5f;
        float x2 = getCellX(toFile) + cellSize * 0.5f;
        float y2 = getCellY(toRank) + cellSize * 0.5f;

        int shaftT = Math.max(4, (Math.round(cellSize * 0.22f) / 2) * 2);
        int headW = Math.max(10, (Math.round(cellSize * 0.50f) / 2) * 2);
        int headL = Math.max(8, Math.round(cellSize * 0.42f));
        float startOffset = cellSize * 0.16f;
        float endInset = cellSize * 0.08f;

        RenderSystem.setShaderColor(r, g, b, alpha);

        int df = Math.abs(toFile - fromFile);
        int dr = Math.abs(toRank - fromRank);
        if ((df == 1 && dr == 2) || (df == 2 && dr == 1)) {
            float elbowX = (df == 2) ? x2 : x1;
            float elbowY = (df == 2) ? y1 : y2;

            float d1x = elbowX - x1;
            float d1y = elbowY - y1;
            float len1 = (float) Math.hypot(d1x, d1y);
            float u1x = d1x / len1;
            float u1y = d1y / len1;

            float halfT = shaftT * 0.5f;
            float seg1StartX = x1 + u1x * startOffset;
            float seg1StartY = y1 + u1y * startOffset;
            float seg1Len = Math.max(2.0f, len1 - startOffset - halfT);
            drawArrowShaftSegment(guiGraphics, seg1StartX, seg1StartY, seg1Len, shaftT, (float) Math.toDegrees(Math.atan2(u1y, u1x)));

            drawArrowShaftSegment(guiGraphics, elbowX - halfT, elbowY, shaftT, shaftT, 0.0f);

            float d2x = x2 - elbowX;
            float d2y = y2 - elbowY;
            float len2 = (float) Math.hypot(d2x, d2y);
            float u2x = d2x / len2;
            float u2y = d2y / len2;
            float angle2 = (float) Math.toDegrees(Math.atan2(u2y, u2x));

            float seg2StartX = elbowX + u2x * halfT;
            float seg2StartY = elbowY + u2y * halfT;
            float seg2Len = Math.max(2.0f, len2 - halfT - endInset - headL);
            drawArrowShaftSegment(guiGraphics, seg2StartX, seg2StartY, seg2Len, shaftT, angle2);

            float headBaseX = seg2StartX + u2x * seg2Len;
            float headBaseY = seg2StartY + u2y * seg2Len;
            drawArrowHead(guiGraphics, headBaseX, headBaseY, headL, headW, angle2);
            return;
        }

        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0f) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));

        float startX = x1 + ux * startOffset;
        float startY = y1 + uy * startOffset;
        float shaftLen = Math.max(2.0f, len - startOffset - endInset - headL);

        drawArrowShaftSegment(guiGraphics, startX, startY, shaftLen, shaftT, angle);

        float headBaseX = startX + ux * shaftLen;
        float headBaseY = startY + uy * shaftLen;
        drawArrowHead(guiGraphics, headBaseX, headBaseY, headL, headW, angle);
    }

    private static void drawArrowShaftSegment(
            GuiGraphics guiGraphics,
            float startX,
            float startY,
            float length,
            int thickness,
            float angleDegrees
    ) {
        int lenInt = Math.max(1, Math.round(length));
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(startX, startY, 0.0f);
        if (angleDegrees != 0.0f) {
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(angleDegrees));
        }
        guiGraphics.blit(
                ChessHighlightTextures.getArrowShaft(),
                0,
                -thickness / 2,
                0,
                0,
                lenInt,
                thickness,
                lenInt,
                thickness
        );
        guiGraphics.pose().popPose();
    }

    private static void drawArrowHead(
            GuiGraphics guiGraphics,
            float baseX,
            float baseY,
            int headLength,
            int headWidth,
            float angleDegrees
    ) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(baseX, baseY, 0.0f);
        if (angleDegrees != 0.0f) {
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(angleDegrees));
        }
        guiGraphics.blit(
                ChessHighlightTextures.getArrowHead(),
                0,
                -headWidth / 2,
                0,
                0,
                headLength,
                headWidth,
                headLength,
                headWidth
        );
        guiGraphics.pose().popPose();
    }

    private void renderDraggedPiece(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int baseMaxSize = Math.max(6, Math.round(cellSize * getPieceScaleFactor(pressedPiece.getPieceType())));
        float mult = ChessConfig.get().getDragScaleMultiplier();
        int draggedMaxSize = Math.round(baseMaxSize * mult);
        int draggedBoxSize = Math.round(cellSize * mult);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        drawPieceFitted(
                guiGraphics,
                pressedPiece,
                mouseX - draggedBoxSize / 2,
                mouseY - draggedBoxSize / 2,
                draggedBoxSize,
                draggedMaxSize
        );

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private void drawPieceFitted(
            GuiGraphics guiGraphics,
            Piece piece,
            int boxX,
            int boxY,
            int boxSize,
            int maxPieceSize
    ) {
        PieceTextures.SpriteInfo sprite = PieceTextures.get(piece);
        if (sprite != null && sprite.cropW() > 0 && sprite.cropH() > 0) {
            float scale = Math.min(
                    (float) maxPieceSize / sprite.cropW(),
                    (float) maxPieceSize / sprite.cropH()
            );
            int drawWidth = Math.max(1, Math.round(sprite.cropW() * scale));
            int drawHeight = Math.max(1, Math.round(sprite.cropH() * scale));
            int x = boxX + (boxSize - drawWidth) / 2;
            int y = boxY + (boxSize - drawHeight) / 2;
            guiGraphics.blit(
                    sprite.location(),
                    x,
                    y,
                    drawWidth,
                    drawHeight,
                    (float) sprite.cropX(),
                    (float) sprite.cropY(),
                    sprite.cropW(),
                    sprite.cropH(),
                    sprite.width(),
                    sprite.height()
            );
        }
    }

    private void renderCoordinates(GuiGraphics guiGraphics) {
        ChessConfig.CoordinateMode coordMode = ChessConfig.get().getCoordinateMode();
        if (coordMode == ChessConfig.CoordinateMode.NONE) {
            return;
        }

        BoardTheme theme = ChessConfig.get().getBoardTheme();
        boolean flipped = gameState.shouldFlipBoard();

        if (coordMode == ChessConfig.CoordinateMode.OUTSIDE) {
            int outColor = 0xFFD0CEC9;
            for (int file = 0; file < 8; file++) {
                String label = String.valueOf((char) ('a' + file));
                int x = getCellX(file) + (cellSize - this.font.width(label)) / 2;
                int y = boardY + boardSize + 2;
                guiGraphics.drawString(this.font, label, x, y, outColor, false);
            }
            for (int rank = 0; rank < 8; rank++) {
                String label = String.valueOf((char) ('1' + rank));
                int x = boardX - this.font.width(label) - 3;
                int y = getCellY(rank) + (cellSize - this.font.lineHeight) / 2;
                guiGraphics.drawString(this.font, label, x, y, outColor, false);
            }
            return;
        }

        int bottomRank = flipped ? 7 : 0;
        int leftFile = flipped ? 7 : 0;

        float scale = cellSize >= 32 ? 0.62f : 0.55f;

        for (int file = 0; file < 8; file++) {
            String label = String.valueOf((char) ('a' + file));
            boolean isLight = (file + bottomRank) % 2 != 0;
            int color = isLight ? theme.getDarkSquare() : theme.getLightSquare();

            float drawX = getCellX(file) + cellSize - 1.0f - this.font.width(label) * scale;
            float drawY = getCellY(bottomRank) + cellSize - 1.0f - (this.font.lineHeight - 1) * scale;

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(drawX, drawY, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawString(this.font, label, 0, 0, color, false);
            guiGraphics.pose().popPose();
        }

        for (int rank = 0; rank < 8; rank++) {
            String label = String.valueOf((char) ('1' + rank));
            boolean isLight = (leftFile + rank) % 2 != 0;
            int color = isLight ? theme.getDarkSquare() : theme.getLightSquare();

            float drawX = getCellX(leftFile) + 1.0f;
            float drawY = getCellY(rank) + 1.0f;

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(drawX, drawY, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawString(this.font, label, 0, 0, color, false);
            guiGraphics.pose().popPose();
        }
    }

    private void renderHistoryPanel(GuiGraphics guiGraphics) {
        guiGraphics.fill(historyX - 1, historyY - 1, historyX + historyWidth + 1, historyY + historyHeight + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(historyX, historyY, historyX + historyWidth, historyY + historyHeight, COLOR_PANEL_BG);

        int headerH = this.font.lineHeight + 8;
        guiGraphics.fill(historyX, historyY, historyX + historyWidth, historyY + headerH, COLOR_PANEL_DARK);
        guiGraphics.fill(historyX, historyY + headerH, historyX + historyWidth, historyY + headerH + 1, COLOR_PANEL_BORDER);

        int pad = 5;
        int innerX = historyX + pad;
        guiGraphics.drawString(this.font, Component.translatable("gui.twodchessmod.history_title"), innerX, historyY + 4, COLOR_INFO, false);

        int bottomReserve = 25;
        boolean showBlockedMsg = System.nanoTime() < this.copyBlockedUntilNanos;
        boolean showPremove = !showBlockedMsg && gameState.hasPremoves();
        int hintTopY = historyY + historyHeight - bottomReserve;

        if (showBlockedMsg) {
            Component msg = Component.translatable("gui.twodchessmod.copy_moves_online_locked");
            int msgH = this.font.split(msg, historyWidth - 8).size() * (this.font.lineHeight + 1) + 4;
            hintTopY -= msgH;
            drawWrappedText(guiGraphics, msg, historyX + 4, hintTopY + 2, historyWidth - 8, COLOR_WARNING);
        } else if (showPremove) {
            Component msg = Component.translatable("gui.twodchessmod.premove_hint");
            int msgH = this.font.split(msg, historyWidth - 8).size() * (this.font.lineHeight + 1) + 4;
            hintTopY -= msgH;
            drawWrappedText(guiGraphics, msg, historyX + 4, hintTopY + 2, historyWidth - 8, 0xFFE57373);
        }

        int y = historyY + headerH + 5;
        List<String> moves = gameState.getMoveHistory();
        int pairCount = (moves.size() + 1) / 2;

        int lineHeight = this.font.lineHeight + 2;
        int availableH = Math.max(lineHeight, hintTopY - 2 - y);
        int maxVisibleLines = Math.max(1, availableH / lineHeight);
        int maxScroll = Math.max(0, pairCount - maxVisibleLines);
        this.historyScrollOffset = Math.max(0, Math.min(this.historyScrollOffset, maxScroll));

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

        for (int i = 0; i < maxVisibleLines && (historyScrollOffset + i) < pairCount; i++) {
            int pairIdx = historyScrollOffset + i;
            int whiteIdx = pairIdx * 2;
            int blackIdx = whiteIdx + 1;

            int lineY = y + i * lineHeight;
            String numStr = (pairIdx + 1) + ". ";
            int curX = innerX;
            guiGraphics.drawString(this.font, numStr, curX, lineY, COLOR_MUTED, false);
            curX += this.font.width(numStr);

            String wMove = moves.get(whiteIdx);
            guiGraphics.drawString(this.font, wMove, curX, lineY, whiteMoveColor, false);
            curX += this.font.width(wMove) + 4;

            if (blackIdx < moves.size()) {
                guiGraphics.drawString(this.font, moves.get(blackIdx), curX, lineY, blackMoveColor, false);
            }
        }
    }

    private record CaptureSummary(List<Piece> capturedWhite, List<Piece> capturedBlack, int whiteAdvantage) {
    }

    private static CaptureSummary computeCaptureSummary(Board board) {
        int wP = 0, wN = 0, wB = 0, wR = 0, wQ = 0;
        int bP = 0, bN = 0, bB = 0, bR = 0, bQ = 0;

        for (int rank = 0; rank < 8; rank++) {
            for (int file = 0; file < 8; file++) {
                Piece piece = board.getPiece(SQUARES[file][rank]);
                if (piece == Piece.NONE) {
                    continue;
                }
                switch (piece) {
                    case WHITE_PAWN -> wP++;
                    case WHITE_KNIGHT -> wN++;
                    case WHITE_BISHOP -> wB++;
                    case WHITE_ROOK -> wR++;
                    case WHITE_QUEEN -> wQ++;
                    case BLACK_PAWN -> bP++;
                    case BLACK_KNIGHT -> bN++;
                    case BLACK_BISHOP -> bB++;
                    case BLACK_ROOK -> bR++;
                    case BLACK_QUEEN -> bQ++;
                    default -> {
                    }
                }
            }
        }

        int extraWhitePromoted = Math.max(0, wQ - 1) + Math.max(0, wR - 2) + Math.max(0, wB - 2) + Math.max(0, wN - 2);
        int extraBlackPromoted = Math.max(0, bQ - 1) + Math.max(0, bR - 2) + Math.max(0, bB - 2) + Math.max(0, bN - 2);

        List<Piece> capturedWhite = new ArrayList<>();
        addCopies(capturedWhite, Piece.WHITE_QUEEN, Math.max(0, 1 - wQ));
        addCopies(capturedWhite, Piece.WHITE_ROOK, Math.max(0, 2 - wR));
        addCopies(capturedWhite, Piece.WHITE_BISHOP, Math.max(0, 2 - wB));
        addCopies(capturedWhite, Piece.WHITE_KNIGHT, Math.max(0, 2 - wN));
        addCopies(capturedWhite, Piece.WHITE_PAWN, Math.max(0, 8 - wP - extraWhitePromoted));

        List<Piece> capturedBlack = new ArrayList<>();
        addCopies(capturedBlack, Piece.BLACK_QUEEN, Math.max(0, 1 - bQ));
        addCopies(capturedBlack, Piece.BLACK_ROOK, Math.max(0, 2 - bR));
        addCopies(capturedBlack, Piece.BLACK_BISHOP, Math.max(0, 2 - bB));
        addCopies(capturedBlack, Piece.BLACK_KNIGHT, Math.max(0, 2 - bN));
        addCopies(capturedBlack, Piece.BLACK_PAWN, Math.max(0, 8 - bP - extraBlackPromoted));

        int whiteMat = wP + wN * 3 + wB * 3 + wR * 5 + wQ * 9;
        int blackMat = bP + bN * 3 + bB * 3 + bR * 5 + bQ * 9;
        return new CaptureSummary(capturedWhite, capturedBlack, whiteMat - blackMat);
    }

    private static void addCopies(List<Piece> list, Piece piece, int count) {
        for (int i = 0; i < count; i++) {
            list.add(piece);
        }
    }

    private int[] getPromotionBoxBounds() {
        int promoCell = Math.max(20, cellSize);
        int pad = 4;
        int boxW = promoCell * 4 + pad * 2;
        int boxH = promoCell + pad * 2;
        int boxX = boardX + (boardSize - boxW) / 2;
        int boxY = boardY + (boardSize - boxH) / 2;
        return new int[]{boxX, boxY, boxW, boxH, promoCell, pad};
    }

    private void renderPromotionOverlay(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.fill(boardX, boardY, boardX + boardSize, boardY + boardSize, 0x77000000);

        int[] bounds = getPromotionBoxBounds();
        int boxX = bounds[0];
        int boxY = bounds[1];
        int boxW = bounds[2];
        int boxH = bounds[3];
        int promoCell = bounds[4];
        int pad = bounds[5];

        guiGraphics.fill(boxX - 2, boxY - 2, boxX + boxW + 2, boxY + boxH + 2, ChessConfig.get().getBoardTheme().getBorder());
        guiGraphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, COLOR_PROMO_BG);

        int titleY = Math.max(4, boxY - 14);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable("gui.twodchessmod.choose_promotion"),
                boxX + boxW / 2,
                titleY,
                0xFFFFFFFF
        );

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        for (int i = 0; i < PROMOTION_ORDER.length; i++) {
            int tileX = boxX + pad + i * promoCell;
            int tileY = boxY + pad;

            boolean hovered = mouseX >= tileX && mouseX < tileX + promoCell
                    && mouseY >= tileY && mouseY < tileY + promoCell;
            if (hovered) {
                guiGraphics.fill(tileX, tileY, tileX + promoCell, tileY + promoCell, COLOR_PROMO_HOVER);
            }

            Piece piece = getPromotionPiece(promotionSide, PROMOTION_ORDER[i]);
            int maxPieceSize = Math.max(10, Math.round(promoCell * getPieceScaleFactor(PROMOTION_ORDER[i]) * 1.05f));
            drawPieceFitted(guiGraphics, piece, tileX, tileY, promoCell, maxPieceSize);
        }
        RenderSystem.disableBlend();
    }

    private static Piece getPromotionPiece(Side side, PieceType type) {
        if (side == Side.WHITE) {
            return switch (type) {
                case QUEEN -> Piece.WHITE_QUEEN;
                case ROOK -> Piece.WHITE_ROOK;
                case BISHOP -> Piece.WHITE_BISHOP;
                case KNIGHT -> Piece.WHITE_KNIGHT;
                default -> Piece.NONE;
            };
        }
        return switch (type) {
            case QUEEN -> Piece.BLACK_QUEEN;
            case ROOK -> Piece.BLACK_ROOK;
            case BISHOP -> Piece.BLACK_BISHOP;
            case KNIGHT -> Piece.BLACK_KNIGHT;
            default -> Piece.NONE;
        };
    }

    private int[] getSurrenderDialogBounds() {
        int dialogW = Math.min(this.width - 20, 224);
        int dialogH = 74;
        int dialogX = (this.width - dialogW) / 2;
        int dialogY = (this.height - dialogH) / 2;
        int btnW = (dialogW - 24) / 2;
        int btnH = 20;
        int btnY = dialogY + dialogH - btnH - 10;
        int yesX = dialogX + 8;
        int noX = dialogX + dialogW - btnW - 8;
        return new int[]{dialogX, dialogY, dialogW, dialogH, yesX, noX, btnY, btnW, btnH};
    }

    private void renderSurrenderDialog(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.fill(0, 0, this.width, this.height, 0x88000000);

        int[] b = getSurrenderDialogBounds();
        int dx = b[0], dy = b[1], dw = b[2], dh = b[3];
        int yesX = b[4], noX = b[5], btnY = b[6], btnW = b[7], btnH = b[8];

        guiGraphics.fill(dx - 1, dy - 1, dx + dw + 1, dy + dh + 1, COLOR_PANEL_BORDER);
        guiGraphics.fill(dx, dy, dx + dw, dy + dh, COLOR_PANEL_BG);

        boolean isDrawConfirm = pendingSurrenderAction == PendingSurrenderAction.OFFER_DRAW;
        drawWrappedCenteredText(
                guiGraphics,
                Component.translatable(isDrawConfirm
                        ? "gui.twodchessmod.offer_draw_confirm_title"
                        : "gui.twodchessmod.surrender_title"),
                dx + dw / 2,
                dy + 10,
                dw - 16,
                COLOR_INFO
        );

        boolean hoverYes = mouseX >= yesX && mouseX < yesX + btnW && mouseY >= btnY && mouseY < btnY + btnH;
        boolean hoverNo = mouseX >= noX && mouseX < noX + btnW && mouseY >= btnY && mouseY < btnY + btnH;

        int yesBorder = isDrawConfirm ? COLOR_ACTIVE_BORDER : 0xFFE04B4B;
        int yesBg = isDrawConfirm ? (hoverYes ? 0xFF4E8235 : 0xFF3E6B29) : (hoverYes ? 0xFF963232 : 0xFF7A2828);
        guiGraphics.fill(yesX - 1, btnY - 1, yesX + btnW + 1, btnY + btnH + 1, yesBorder);
        guiGraphics.fill(yesX, btnY, yesX + btnW, btnY + btnH, yesBg);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable(isDrawConfirm
                        ? "gui.twodchessmod.offer_draw_confirm"
                        : "gui.twodchessmod.surrender_confirm"),
                yesX + btnW / 2,
                btnY + (btnH - this.font.lineHeight) / 2,
                isDrawConfirm ? 0xFFFFFFFF : 0xFFFFE6E6
        );

        guiGraphics.fill(noX - 1, btnY - 1, noX + btnW + 1, btnY + btnH + 1, hoverNo ? 0xFF6B6862 : COLOR_PANEL_BORDER);
        guiGraphics.fill(noX, btnY, noX + btnW, btnY + btnH, hoverNo ? 0xFF3E3B37 : 0xFF302E2B);
        guiGraphics.drawCenteredString(
                this.font,
                Component.translatable("gui.twodchessmod.surrender_cancel"),
                noX + btnW / 2,
                btnY + (btnH - this.font.lineHeight) / 2,
                COLOR_INFO
        );
    }

    private void drawWrappedCenteredText(GuiGraphics guiGraphics, Component text, int centerX, int y, int maxWidth, int color) {
        List<FormattedCharSequence> lines = this.font.split(text, maxWidth);
        int currentY = y;
        for (FormattedCharSequence line : lines) {
            guiGraphics.drawCenteredString(this.font, line, centerX, currentY, color);
            currentY += this.font.lineHeight + 2;
        }
    }

    private void confirmSurrenderAction() {
        PendingSurrenderAction action = this.pendingSurrenderAction;
        this.pendingSurrenderAction = null;
        if (action == null) {
            return;
        }

        if (action == PendingSurrenderAction.OFFER_DRAW) {
            gameState.sendDrawOffer();
            cancelDrag();
            refreshWidgets();
            return;
        }

        gameState.surrenderCurrentGame();
        if (action == PendingSurrenderAction.SELECT_MODE && this.pendingTargetMode != null) {
            gameState.setMode(this.pendingTargetMode);
            this.pendingTargetMode = null;
        } else if (action == PendingSurrenderAction.SELECT_DIFFICULTY && this.pendingTargetDifficulty != null) {
            gameState.setDifficulty(this.pendingTargetDifficulty);
            this.pendingTargetDifficulty = null;
        } else if (action == PendingSurrenderAction.SELECT_COLOR && this.pendingTargetSide != null) {
            gameState.setHumanSide(this.pendingTargetSide);
            this.pendingTargetSide = null;
        } else if (action == PendingSurrenderAction.SELECT_TIME_CONTROL && this.pendingTargetTimeControl != null) {
            gameState.setSelectedTimeControl(this.pendingTargetTimeControl);
            this.pendingTargetTimeControl = null;
        }

        clearSelection();
        clearAnnotations();
        cancelPromotion();
        cancelDrag();
        refreshWidgets();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (pendingSurrenderAction != null) {
            if (button == 0) {
                int[] bounds = getSurrenderDialogBounds();
                int yesX = bounds[4];
                int noX = bounds[5];
                int btnY = bounds[6];
                int btnW = bounds[7];
                int btnH = bounds[8];

                if (mouseY >= btnY && mouseY < btnY + btnH) {
                    if (mouseX >= yesX && mouseX < yesX + btnW) {
                        confirmSurrenderAction();
                        return true;
                    }
                    if (mouseX >= noX && mouseX < noX + btnW) {
                        this.pendingSurrenderAction = null;
                        this.pendingTargetDifficulty = null;
                        return true;
                    }
                }
            }
            this.pendingSurrenderAction = null;
            return true;
        }

        if (isPromotionOpen()) {
            if (button == 0) {
                int[] bounds = getPromotionBoxBounds();
                int boxX = bounds[0];
                int boxY = bounds[1];
                int promoCell = bounds[4];
                int pad = bounds[5];

                int tilesStartX = boxX + pad;
                int tilesStartY = boxY + pad;
                if (mouseX >= tilesStartX && mouseX < tilesStartX + promoCell * 4
                        && mouseY >= tilesStartY && mouseY < tilesStartY + promoCell) {
                    int index = (int) ((mouseX - tilesStartX) / promoCell);
                    PieceType chosenType = PROMOTION_ORDER[index];
                    if (pendingPremovePromoFrom != null && pendingPremovePromoTo != null) {
                        gameState.queuePremove(pendingPremovePromoFrom, pendingPremovePromoTo, chosenType);
                    } else if (pendingPromotionMoves != null) {
                        for (Move candidate : pendingPromotionMoves) {
                            if (candidate.getPromotion().getPieceType() == chosenType) {
                                gameState.makeHumanMove(candidate, true);
                                break;
                            }
                        }
                    }
                    cancelPromotion();
                    clearSelection();
                    return true;
                }
            }
            cancelPromotion();
            clearSelection();
            return true;
        }

        // ПКМ по доске: стрелки и подсветка клеток + отмена премувов кликом ПКМ
        if (button == 1) {
            Square rightClicked = getSquareAt(mouseX, mouseY);
            if (rightClicked != null) {
                this.rmbStartSquare = rightClicked;
                this.rmbDragging = true;
                return true;
            }
            cancelRmbDraw();
            return false;
        }

        if (this.openDropdown != DropdownKind.NONE && this.leftTab == LeftTab.MENU) {
            if (isMouseOverOpenDropdown(mouseX, mouseY)) {
                if (button == 0) {
                    handleDropdownClick(mouseX, mouseY);
                }
                return true;
            }
            Button anchor = getDropdownAnchorButton(this.openDropdown);
            boolean onAnchor = anchor != null && anchor.visible && anchor.active
                    && mouseX >= anchor.getX() && mouseX < anchor.getX() + anchor.getWidth()
                    && mouseY >= anchor.getY() && mouseY < anchor.getY() + anchor.getHeight();
            if (!onAnchor) {
                this.openDropdown = DropdownKind.NONE;
            }
        }

        if (button == 0 && copyMovesButton.visible && !copyMovesButton.active
                && mouseX >= copyMovesButton.getX() && mouseX < copyMovesButton.getX() + copyMovesButton.getWidth()
                && mouseY >= copyMovesButton.getY() && mouseY < copyMovesButton.getY() + copyMovesButton.getHeight()) {
            this.copyBlockedUntilNanos = System.nanoTime() + 3_000_000_000L;
            return true;
        }

        if (this.leftTab == LeftTab.PLAYERS && button == 0) {
            int fy = this.filterTabBounds[6];
            int fh = this.filterTabBounds[7];
            if (mouseY >= fy && mouseY < fy + fh) {
                PlayerFilter[] filters = PlayerFilter.values();
                for (int i = 0; i < 3; i++) {
                    int fx = this.filterTabBounds[i * 2];
                    int fw = this.filterTabBounds[i * 2 + 1];
                    if (mouseX >= fx && mouseX < fx + fw) {
                        this.playerFilter = filters[i];
                        this.playersScrollOffset = 0;
                        return true;
                    }
                }
            }
            for (PlayerActionHitbox hit : this.playerActionHitboxes) {
                if (mouseX >= hit.x() && mouseX < hit.x() + hit.w()
                        && mouseY >= hit.y() && mouseY < hit.y() + hit.h()) {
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
        }

        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }

        if (button != 0) {
            return false;
        }

        Square clickedSquare = getSquareAt(mouseX, mouseY);
        if (clickedSquare == null) {
            clearSelection();
            cancelDrag();
            return false;
        }

        clearAnnotations();

        if (gameState.isGameOver()) {
            return false;
        }

        boolean canMoveNow = gameState.isHumanTurn();
        boolean canPremove = !canMoveNow && gameState.canUsePremoves();
        if (!canMoveNow && !canPremove) {
            return false;
        }

        if (selectedSquare != null) {
            if (clickedSquare == selectedSquare) {
                Piece piece = getSelectablePiece(clickedSquare, canPremove);
                if (piece != Piece.NONE) {
                    startPotentialDrag(clickedSquare, piece, mouseX, mouseY, true);
                } else {
                    clearSelection();
                }
                return true;
            }

            if (tryCommitMove(selectedSquare, clickedSquare, canPremove, true)) {
                return true;
            }
        }

        selectAndArmDrag(clickedSquare, canPremove, mouseX, mouseY);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (pendingSurrenderAction != null) {
            return true;
        }
        if (button == 1 && rmbStartSquare != null) {
            this.rmbDragging = true;
            return true;
        }
        if (button == 0 && pressedSquare != null && pressedPiece != Piece.NONE) {
            if (!isDragging) {
                double dist = Math.hypot(mouseX - pressMouseX, mouseY - pressMouseY);
                if (dist > DRAG_THRESHOLD_PX) {
                    this.isDragging = true;
                    this.dragClearedSelection = false;
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (pendingSurrenderAction != null) {
            return true;
        }
        if (button == 1 && rmbStartSquare != null) {
            Square startSquare = this.rmbStartSquare;
            cancelRmbDraw();
            Square endSquare = getSquareAt(mouseX, mouseY);
            if (endSquare != null) {
                if (endSquare == startSquare) {
                    if (gameState.hasPremoves()) {
                        gameState.clearPremoves();
                        clearSelection();
                        cancelDrag();
                    } else if (!highlightedSquares.remove(endSquare)) {
                        highlightedSquares.add(endSquare);
                    }
                } else {
                    BoardArrow arrow = new BoardArrow(startSquare, endSquare);
                    if (!drawnArrows.remove(arrow)) {
                        drawnArrows.add(arrow);
                    }
                }
            }
            return true;
        }

        if (button == 0 && pressedSquare != null) {
            boolean wasDragging = this.isDragging;
            boolean wasReselect = this.dragClearedSelection;
            Square from = this.pressedSquare;
            cancelDrag();

            if (wasDragging) {
                Square target = getSquareAt(mouseX, mouseY);
                if (target != null && target != from) {
                    boolean canMoveNow = gameState.isHumanTurn();
                    boolean canPremove = !canMoveNow && gameState.canUsePremoves();
                    if (!tryCommitMove(from, target, canPremove, false)) {
                        clearSelection();
                    }
                } else if (target == null) {
                    clearSelection();
                }
                return true;
            }

            if (wasReselect) {
                clearSelection();
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void startPotentialDrag(Square square, Piece piece, double mouseX, double mouseY, boolean wasAlreadySelected) {
        this.pressedSquare = square;
        this.pressedPiece = piece;
        this.pressMouseX = mouseX;
        this.pressMouseY = mouseY;
        this.isDragging = false;
        this.dragClearedSelection = wasAlreadySelected;
    }

    private void selectAndArmDrag(Square square, boolean canPremove, double mouseX, double mouseY) {
        Piece piece = getSelectablePiece(square, canPremove);
        if (piece == Piece.NONE) {
            clearSelection();
            cancelDrag();
            return;
        }

        rebuildTargetsForSquare(square, canPremove);
        startPotentialDrag(square, piece, mouseX, mouseY, false);
    }

    private Piece getSelectablePiece(Square square, boolean canPremove) {
        if (canPremove) {
            Piece[][] preview = gameState.getPreviewPieces();
            Piece piece = preview[square.getFile().ordinal()][square.getRank().ordinal()];
            if (piece != Piece.NONE && piece.getPieceSide() == gameState.getControlledSide()) {
                return piece;
            }
            return Piece.NONE;
        }

        Board board = gameState.getBoard();
        Piece piece = board.getPiece(square);
        if (piece != Piece.NONE && piece.getPieceSide() == board.getSideToMove()) {
            return piece;
        }
        return Piece.NONE;
    }

    private boolean tryCommitMove(Square from, Square to, boolean canPremove, boolean animate) {
        if (canPremove) {
            if (!selectionIsPremove || selectedSquare != from) {
                this.premoveTargets.clear();
                this.premoveTargets.addAll(gameState.getPremoveTargetsFrom(from));
            }
            if (!this.premoveTargets.contains(to)) {
                return false;
            }
            if (gameState.isPremovePromotionMove(from, to)) {
                this.pendingPremovePromoFrom = from;
                this.pendingPremovePromoTo = to;
                this.promotionSide = gameState.getControlledSide();
                return true;
            }
            gameState.queuePremove(from, to, PieceType.NONE);
            clearSelection();
            return true;
        }

        List<Move> candidates;
        if (selectedSquare == from && !selectionIsPremove) {
            candidates = legalTargets.get(to);
        } else {
            candidates = new ArrayList<>();
            for (Move move : gameState.getLegalMoves()) {
                if (move.getFrom() == from && move.getTo() == to) {
                    candidates.add(move);
                }
            }
        }

        if (candidates == null || candidates.isEmpty()) {
            return false;
        }

        if (candidates.size() == 1) {
            gameState.makeHumanMove(candidates.get(0), animate);
            clearSelection();
        } else {
            this.pendingPromotionMoves = candidates;
            this.promotionSide = gameState.getBoard().getSideToMove();
        }
        return true;
    }

    private Square getSquareAt(double mouseX, double mouseY) {
        if (mouseX < boardX || mouseX >= boardX + boardSize || mouseY < boardY || mouseY >= boardY + boardSize) {
            return null;
        }
        int col = (int) ((mouseX - boardX) / cellSize);
        int row = (int) ((mouseY - boardY) / cellSize);
        boolean flipped = gameState.shouldFlipBoard();
        int file = flipped ? (7 - col) : col;
        int rank = flipped ? row : (7 - row);
        return SQUARES[file][rank];
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (pendingSurrenderAction != null) {
            return true;
        }

        if (this.leftTab == LeftTab.PLAYERS && mouseX >= menuBoxX && mouseX <= menuBoxX + menuBoxW
                && mouseY >= menuY - 5 && mouseY <= menuY - 5 + playersBoxH) {
            if (scrollY > 0) {
                this.playersScrollOffset = Math.max(0, this.playersScrollOffset - 1);
            } else if (scrollY < 0) {
                this.playersScrollOffset++;
            }
            return true;
        }

        if (mouseX >= historyX && mouseX <= historyX + historyWidth
                && mouseY >= historyY && mouseY <= historyY + historyHeight) {
            if (scrollY > 0) {
                this.historyScrollOffset = Math.max(0, this.historyScrollOffset - 1);
            } else if (scrollY < 0) {
                this.historyScrollOffset++;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pendingSurrenderAction != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.pendingSurrenderAction = null;
            }
            return true;
        }
        if (isPromotionOpen() && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            cancelPromotion();
            clearSelection();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private int getCellX(int file) {
        int col = gameState.shouldFlipBoard() ? (7 - file) : file;
        return boardX + col * cellSize;
    }

    private int getCellY(int rank) {
        int row = gameState.shouldFlipBoard() ? rank : (7 - rank);
        return boardY + row * cellSize;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}