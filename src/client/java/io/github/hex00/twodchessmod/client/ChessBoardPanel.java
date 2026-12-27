package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.github.hex00.twodchessmod.chess.MatchStatus;
import io.github.hex00.twodchessmod.chess.TimeControl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChessBoardPanel {
    private static final int COLOR_PREMOVE_SQUARE = 0x75E03C3C;
    private static final int COLOR_RMB_HIGHLIGHT = 0x88EB6150;
    private static final int COLOR_HOVER_BORDER = 0xC8FFFFFF;
    private static final int COLOR_PROMO_BG = 0xF0EFEAD8;
    private static final int COLOR_PROMO_HOVER = 0x80F7EC59;
    private static final double DRAG_THRESHOLD_PX = 4.0;
    private CaptureSummary cachedCaptureSummary;
    private long cachedCaptureVersion = -1L;
    private final Set<Square> cachedPremoveSquares = new HashSet<>();
    private long cachedPremoveVersion = -1L;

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

    private record CaptureSummary(List<Piece> capturedWhite, List<Piece> capturedBlack, int whiteAdvantage) {
    }

    private record CardIdentity(Component displayName, boolean isBot, ResourceLocation skinTexture) {
    }

    private record StatusBanner(Component text, int bgColor, int borderColor, int textColor) {
    }

    private int cellSize;
    private int boardSize;
    private int boardX;
    private int boardY;
    private int statusBarY;

    private Square selectedSquare;
    private final Map<Square, List<Move>> legalTargets = new HashMap<>();
    private final Set<Square> premoveTargets = new HashSet<>();
    private boolean selectionIsPremove = false;

    private Square pressedSquare;
    private Piece pressedPiece = Piece.NONE;
    private double pressMouseX;
    private double pressMouseY;
    private boolean isDragging = false;
    private boolean dragClearedSelection = false;

    private final List<BoardArrow> drawnArrows = new ArrayList<>();
    private final Set<Square> highlightedSquares = new HashSet<>();
    private Square rmbStartSquare;
    private boolean rmbDragging = false;

    private List<Move> pendingPromotionMoves;
    private Square pendingPremovePromoFrom;
    private Square pendingPremovePromoTo;
    private Side promotionSide = Side.WHITE;

    public void setBounds(int cellSize, int boardSize, int boardX, int boardY, int statusBarY) {
        this.cellSize = cellSize;
        this.boardSize = boardSize;
        this.boardX = boardX;
        this.boardY = boardY;
        this.statusBarY = statusBarY;
    }

    public void clearSelection() {
        this.selectedSquare = null;
        this.legalTargets.clear();
        this.premoveTargets.clear();
        this.selectionIsPremove = false;
    }

    public void clearAnnotations() {
        this.drawnArrows.clear();
        this.highlightedSquares.clear();
    }

    public void cancelDrag() {
        this.pressedSquare = null;
        this.pressedPiece = Piece.NONE;
        this.isDragging = false;
        this.dragClearedSelection = false;
    }

    public void cancelRmbDraw() {
        this.rmbStartSquare = null;
        this.rmbDragging = false;
    }

    public boolean isPromotionOpen() {
        return (this.pendingPromotionMoves != null && !this.pendingPromotionMoves.isEmpty())
                || (this.pendingPremovePromoFrom != null && this.pendingPremovePromoTo != null);
    }

    public void cancelPromotion() {
        this.pendingPromotionMoves = null;
        this.pendingPremovePromoFrom = null;
        this.pendingPremovePromoTo = null;
    }

    public void onStateChanged(ChessGameState gameState) {
        cancelPromotion();
        if (gameState.isGameOver()) {
            clearSelection();
            cancelDrag();
            return;
        }

        boolean canMoveNow = gameState.isHumanTurn();
        boolean canPremove = !canMoveNow && gameState.canUsePremoves();

        if (this.isDragging && this.pressedSquare != null) {
            Piece kept = getSelectablePiece(gameState, this.pressedSquare, canPremove);
            if ((canMoveNow || canPremove) && kept != Piece.NONE) {
                this.pressedPiece = kept;
                rebuildTargetsForSquare(gameState, this.pressedSquare, canPremove);
            } else {
                cancelDrag();
                clearSelection();
            }
        } else if (this.selectedSquare != null) {
            Piece kept = getSelectablePiece(gameState, this.selectedSquare, canPremove);
            if ((canMoveNow || canPremove) && kept != Piece.NONE) {
                rebuildTargetsForSquare(gameState, this.selectedSquare, canPremove);
            } else {
                clearSelection();
            }
        }
    }

    public void renderBoardAndCards(GuiGraphics guiGraphics, Font font, ChessGameState gameState, int mouseX, int mouseY) {
        long version = gameState.getStateVersion();
        if (this.cachedCaptureSummary == null || this.cachedCaptureVersion != version) {
            this.cachedCaptureSummary = computeCaptureSummary(gameState.getBoard());
            this.cachedCaptureVersion = version;
        }
        CaptureSummary captureSummary = this.cachedCaptureSummary;
        Side bottomSide = gameState.shouldFlipBoard() ? Side.BLACK : Side.WHITE;
        Side topSide = bottomSide.flip();

        renderPlayerCard(guiGraphics, font, gameState, topSide,
                this.boardX, this.boardY - ChessScreen.CARD_GAP - ChessScreen.CARD_HEIGHT, this.boardSize, captureSummary);
        int bottomCardGap = ChessConfig.get().getCoordinateMode() == ChessConfig.CoordinateMode.OUTSIDE ? 12 : ChessScreen.CARD_GAP;
        renderPlayerCard(guiGraphics, font, gameState, bottomSide,
                this.boardX, this.boardY + this.boardSize + bottomCardGap, this.boardSize, captureSummary);

        renderBoard(guiGraphics, gameState, mouseX, mouseY);
        renderCoordinates(guiGraphics, font, gameState);
        renderArrows(guiGraphics, gameState, mouseX, mouseY);
        renderBottomStatusBanner(guiGraphics, font, gameState);

        if (this.isDragging && this.pressedPiece != Piece.NONE) {
            renderDraggedPiece(guiGraphics, mouseX, mouseY);
        }
    }

    public void renderPromotionIfOpen(GuiGraphics guiGraphics, Font font, int mouseX, int mouseY) {
        if (!isPromotionOpen()) {
            return;
        }
        guiGraphics.fill(this.boardX, this.boardY, this.boardX + this.boardSize, this.boardY + this.boardSize, 0x77000000);

        int[] bounds = getPromotionBoxBounds();
        int boxX = bounds[0], boxY = bounds[1], boxW = bounds[2], boxH = bounds[3], promoCell = bounds[4], pad = bounds[5];

        guiGraphics.fill(boxX - 2, boxY - 2, boxX + boxW + 2, boxY + boxH + 2, ChessConfig.get().getBoardTheme().getBorder());
        guiGraphics.fill(boxX, boxY, boxX + boxW, boxY + boxH, COLOR_PROMO_BG);

        int titleY = Math.max(4, boxY - 14);
        guiGraphics.drawCenteredString(font, Component.translatable("gui.twodchessmod.choose_promotion"),
                boxX + boxW / 2, titleY, 0xFFFFFFFF);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        for (int i = 0; i < PROMOTION_ORDER.length; i++) {
            int tileX = boxX + pad + i * promoCell;
            int tileY = boxY + pad;
            if (mouseX >= tileX && mouseX < tileX + promoCell && mouseY >= tileY && mouseY < tileY + promoCell) {
                guiGraphics.fill(tileX, tileY, tileX + promoCell, tileY + promoCell, COLOR_PROMO_HOVER);
            }
            Piece piece = getPromotionPiece(this.promotionSide, PROMOTION_ORDER[i]);
            int maxPieceSize = Math.max(10, Math.round(promoCell * getPieceScaleFactor(PROMOTION_ORDER[i]) * 1.05f));
            ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(piece), tileX, tileY, promoCell, maxPieceSize);
        }
        RenderSystem.disableBlend();
    }

    public boolean handlePromotionClick(double mouseX, double mouseY, int button, ChessGameState gameState) {
        if (button == 0) {
            int[] bounds = getPromotionBoxBounds();
            int boxX = bounds[0], boxY = bounds[1], promoCell = bounds[4], pad = bounds[5];
            int tilesStartX = boxX + pad;
            int tilesStartY = boxY + pad;
            if (mouseX >= tilesStartX && mouseX < tilesStartX + promoCell * 4
                    && mouseY >= tilesStartY && mouseY < tilesStartY + promoCell) {
                int index = (int) ((mouseX - tilesStartX) / promoCell);
                PieceType chosenType = PROMOTION_ORDER[index];
                if (this.pendingPremovePromoFrom != null && this.pendingPremovePromoTo != null) {
                    ChessSounds.playSelect();
                    gameState.queuePremove(this.pendingPremovePromoFrom, this.pendingPremovePromoTo, chosenType);
                } else if (this.pendingPromotionMoves != null) {
                    for (Move candidate : this.pendingPromotionMoves) {
                        if (candidate.getPromotion().getPieceType() == chosenType) {
                            if (gameState.getMode() == ChessGameState.GameMode.ONLINE) {
                                ChessSounds.playSelect();
                            }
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

    public boolean handleRightPress(double mouseX, double mouseY, ChessGameState gameState) {
        Square rightClicked = getSquareAt(mouseX, mouseY, gameState);
        if (rightClicked != null) {
            this.rmbStartSquare = rightClicked;
            this.rmbDragging = true;
            return true;
        }
        cancelRmbDraw();
        return false;
    }

    public boolean handleLeftBoardClick(double mouseX, double mouseY, ChessGameState gameState) {
        Square clickedSquare = getSquareAt(mouseX, mouseY, gameState);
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

        if (this.selectedSquare != null) {
            if (clickedSquare == this.selectedSquare) {
                Piece piece = getSelectablePiece(gameState, clickedSquare, canPremove);
                if (piece != Piece.NONE) {
                    startPotentialDrag(clickedSquare, piece, mouseX, mouseY, true);
                } else {
                    clearSelection();
                }
                return true;
            }
            if (tryCommitMove(gameState, this.selectedSquare, clickedSquare, canPremove, true)) {
                return true;
            }
            if (getSelectablePiece(gameState, clickedSquare, canPremove) == Piece.NONE) {
                ChessSounds.playError();
            }
        }

        selectAndArmDrag(gameState, clickedSquare, canPremove, mouseX, mouseY);
        return true;
    }

    public boolean handleMouseDragged(double mouseX, double mouseY, int button) {
        if (button == 1 && this.rmbStartSquare != null) {
            this.rmbDragging = true;
            return true;
        }
        if (button == 0 && this.pressedSquare != null && this.pressedPiece != Piece.NONE) {
            if (!this.isDragging) {
                double dist = Math.hypot(mouseX - this.pressMouseX, mouseY - this.pressMouseY);
                if (dist > DRAG_THRESHOLD_PX) {
                    this.isDragging = true;
                    this.dragClearedSelection = false;
                }
            }
            return true;
        }
        return false;
    }

    public boolean handleMouseReleased(double mouseX, double mouseY, int button, ChessGameState gameState) {
        if (button == 1 && this.rmbStartSquare != null) {
            Square startSquare = this.rmbStartSquare;
            cancelRmbDraw();
            Square endSquare = getSquareAt(mouseX, mouseY, gameState);
            if (endSquare != null) {
                if (endSquare == startSquare) {
                    if (gameState.hasPremoves()) {
                        gameState.clearPremoves();
                        clearSelection();
                        cancelDrag();
                    } else if (!this.highlightedSquares.remove(endSquare)) {
                        this.highlightedSquares.add(endSquare);
                    }
                } else {
                    BoardArrow arrow = new BoardArrow(startSquare, endSquare);
                    if (!this.drawnArrows.remove(arrow)) {
                        this.drawnArrows.add(arrow);
                    }
                }
            }
            return true;
        }

        if (button == 0 && this.pressedSquare != null) {
            boolean wasDragging = this.isDragging;
            boolean wasReselect = this.dragClearedSelection;
            Square from = this.pressedSquare;
            cancelDrag();

            if (wasDragging) {
                Square target = getSquareAt(mouseX, mouseY, gameState);
                if (target != null && target != from) {
                    boolean canMoveNow = gameState.isHumanTurn();
                    boolean canPremove = !canMoveNow && gameState.canUsePremoves();
                    if (!tryCommitMove(gameState, from, target, canPremove, false)) {
                        ChessSounds.playError();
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
        return false;
    }

    private void rebuildTargetsForSquare(ChessGameState gameState, Square square, boolean canPremove) {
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

    private void startPotentialDrag(Square square, Piece piece, double mouseX, double mouseY, boolean wasAlreadySelected) {
        this.pressedSquare = square;
        this.pressedPiece = piece;
        this.pressMouseX = mouseX;
        this.pressMouseY = mouseY;
        this.isDragging = false;
        this.dragClearedSelection = wasAlreadySelected;
    }

    private void selectAndArmDrag(ChessGameState gameState, Square square, boolean canPremove, double mouseX, double mouseY) {
        Piece piece = getSelectablePiece(gameState, square, canPremove);
        if (piece == Piece.NONE) {
            clearSelection();
            cancelDrag();
            return;
        }
        rebuildTargetsForSquare(gameState, square, canPremove);
        startPotentialDrag(square, piece, mouseX, mouseY, false);
    }

    private static Piece getSelectablePiece(ChessGameState gameState, Square square, boolean canPremove) {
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

    private boolean tryCommitMove(ChessGameState gameState, Square from, Square to, boolean canPremove, boolean animate) {
        if (canPremove) {
            if (!this.selectionIsPremove || this.selectedSquare != from) {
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
                ChessSounds.playSelect();
                return true;
            }
            gameState.queuePremove(from, to, PieceType.NONE);
            clearSelection();
            return true;
        }

        List<Move> candidates;
        if (this.selectedSquare == from && !this.selectionIsPremove) {
            candidates = this.legalTargets.get(to);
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
            ChessSounds.playSelect();
        }
        return true;
    }

    private Square getSquareAt(double mouseX, double mouseY, ChessGameState gameState) {
        if (mouseX < this.boardX || mouseX >= this.boardX + this.boardSize
                || mouseY < this.boardY || mouseY >= this.boardY + this.boardSize) {
            return null;
        }
        int col = (int) ((mouseX - this.boardX) / this.cellSize);
        int row = (int) ((mouseY - this.boardY) / this.cellSize);
        boolean flipped = gameState.shouldFlipBoard();
        int file = flipped ? (7 - col) : col;
        int rank = flipped ? row : (7 - row);
        return SQUARES[file][rank];
    }

    private int getCellX(int file, boolean flipped) {
        int col = flipped ? (7 - file) : file;
        return this.boardX + col * this.cellSize;
    }

    private int getCellY(int rank, boolean flipped) {
        int row = flipped ? rank : (7 - rank);
        return this.boardY + row * this.cellSize;
    }

    private static float getPieceScaleFactor(PieceType type) {
        return PieceThemeManager.getPieceScaleFactor(type, ChessConfig.get().getPieceScale());
    }

    private void renderBoard(GuiGraphics guiGraphics, ChessGameState gameState, int mouseX, int mouseY) {
        long version = gameState.getStateVersion();
        if (this.cachedPremoveVersion != version) {
            this.cachedPremoveSquares.clear();
            for (ChessGameState.Premove premove : gameState.getPremoveQueue()) {
                this.cachedPremoveSquares.add(premove.from());
                this.cachedPremoveSquares.add(premove.to());
            }
            this.cachedPremoveVersion = version;
        }

        BoardTheme theme = ChessConfig.get().getBoardTheme();
        Board board = gameState.getBoard();
        boolean flipped = gameState.shouldFlipBoard();
        Move lastMove = gameState.getLastMove();
        Square checkedKingSquare = board.isKingAttacked() ? board.getKingSquare(board.getSideToMove()) : Square.NONE;

        guiGraphics.fill(this.boardX - 1, this.boardY - 1, this.boardX + this.boardSize + 1, this.boardY + this.boardSize + 1, theme.getBorder());

        for (int rank = 7; rank >= 0; rank--) {
            for (int file = 0; file < 8; file++) {
                Square square = SQUARES[file][rank];
                int x = getCellX(file, flipped);
                int y = getCellY(rank, flipped);

                boolean isLight = (file + rank) % 2 != 0;
                guiGraphics.fill(x, y, x + this.cellSize, y + this.cellSize, isLight ? theme.getLightSquare() : theme.getDarkSquare());

                if (ChessConfig.get().isShowLastMove() && lastMove != null
                        && (square == lastMove.getFrom() || square == lastMove.getTo())) {
                    guiGraphics.fill(x, y, x + this.cellSize, y + this.cellSize, theme.getLastMove());
                }
                if (this.cachedPremoveSquares.contains(square)) {
                    guiGraphics.fill(x, y, x + this.cellSize, y + this.cellSize, COLOR_PREMOVE_SQUARE);
                }
                if (this.highlightedSquares.contains(square)) {
                    guiGraphics.fill(x, y, x + this.cellSize, y + this.cellSize, COLOR_RMB_HIGHLIGHT);
                }
                if (square == this.selectedSquare) {
                    guiGraphics.fill(x, y, x + this.cellSize, y + this.cellSize, this.selectionIsPremove ? COLOR_PREMOVE_SQUARE : theme.getSelected());
                }
            }
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        if (checkedKingSquare != Square.NONE) {
            int cx = getCellX(checkedKingSquare.getFile().ordinal(), flipped);
            int cy = getCellY(checkedKingSquare.getRank().ordinal(), flipped);
            guiGraphics.blit(ChessHighlightTextures.getCheckGlow(), cx, cy, 0, 0, this.cellSize, this.cellSize, this.cellSize, this.cellSize);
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

                int x = getCellX(file, flipped);
                int y = getCellY(rank, flipped);
                int maxPieceSize = Math.max(6, Math.round(this.cellSize * getPieceScaleFactor(piece.getPieceType())));

                if (this.isDragging && square == this.pressedSquare) {
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 0.3f);
                    ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(piece), x, y, this.cellSize, maxPieceSize);
                    RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
                } else {
                    ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(piece), x, y, this.cellSize, maxPieceSize);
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

            int fromX = getCellX(anim.from().getFile().ordinal(), flipped);
            int fromY = getCellY(anim.from().getRank().ordinal(), flipped);
            int toX = getCellX(anim.to().getFile().ordinal(), flipped);
            int toY = getCellY(anim.to().getRank().ordinal(), flipped);

            int drawX = Math.round(fromX + (toX - fromX) * eased);
            int drawY = Math.round(fromY + (toY - fromY) * eased);
            int animMaxSize = Math.max(6, Math.round(this.cellSize * getPieceScaleFactor(anim.piece().getPieceType())));
            ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(anim.piece()), drawX, drawY, this.cellSize, animMaxSize);
        }

        if (this.selectionIsPremove) {
            for (Square target : this.premoveTargets) {
                int x = getCellX(target.getFile().ordinal(), flipped);
                int y = getCellY(target.getRank().ordinal(), flipped);
                Piece targetPiece = displayPieces != null
                        ? displayPieces[target.getFile().ordinal()][target.getRank().ordinal()]
                        : board.getPiece(target);
                if (targetPiece == Piece.NONE) {
                    int dotSize = Math.max(6, Math.round(this.cellSize * 0.28f));
                    int offset = (this.cellSize - dotSize) / 2;
                    RenderSystem.setShaderColor(0.95f, 0.3f, 0.3f, 0.9f);
                    guiGraphics.blit(ChessHighlightTextures.getLegalDot(), x + offset, y + offset, 0, 0, dotSize, dotSize, dotSize, dotSize);
                } else {
                    RenderSystem.setShaderColor(0.95f, 0.3f, 0.3f, 0.95f);
                    guiGraphics.blit(ChessHighlightTextures.getCaptureRing(), x, y, 0, 0, this.cellSize, this.cellSize, this.cellSize, this.cellSize);
                }
            }
        } else if (ChessConfig.get().isShowLegalMoves()) {
            for (Square target : this.legalTargets.keySet()) {
                int x = getCellX(target.getFile().ordinal(), flipped);
                int y = getCellY(target.getRank().ordinal(), flipped);
                if (board.getPiece(target) == Piece.NONE) {
                    int dotSize = Math.max(6, Math.round(this.cellSize * 0.28f));
                    int offset = (this.cellSize - dotSize) / 2;
                    guiGraphics.blit(ChessHighlightTextures.getLegalDot(), x + offset, y + offset, 0, 0, dotSize, dotSize, dotSize, dotSize);
                } else {
                    guiGraphics.blit(ChessHighlightTextures.getCaptureRing(), x, y, 0, 0, this.cellSize, this.cellSize, this.cellSize, this.cellSize);
                }
            }
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();

        if (this.isDragging) {
            Square hoverSquare = getSquareAt(mouseX, mouseY, gameState);
            if (hoverSquare != null) {
                int hx = getCellX(hoverSquare.getFile().ordinal(), flipped);
                int hy = getCellY(hoverSquare.getRank().ordinal(), flipped);
                int t = Math.max(1, Math.min(2, this.cellSize / 12));
                guiGraphics.fill(hx, hy, hx + this.cellSize, hy + t, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx, hy + this.cellSize - t, hx + this.cellSize, hy + this.cellSize, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx, hy + t, hx + t, hy + this.cellSize - t, COLOR_HOVER_BORDER);
                guiGraphics.fill(hx + this.cellSize - t, hy + t, hx + this.cellSize, hy + this.cellSize - t, COLOR_HOVER_BORDER);
            }
        }
    }

    private void renderCoordinates(GuiGraphics guiGraphics, Font font, ChessGameState gameState) {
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
                int x = getCellX(file, flipped) + (this.cellSize - font.width(label)) / 2;
                int y = this.boardY + this.boardSize + 2;
                guiGraphics.drawString(font, label, x, y, outColor, false);
            }
            for (int rank = 0; rank < 8; rank++) {
                String label = String.valueOf((char) ('1' + rank));
                int x = this.boardX - font.width(label) - 3;
                int y = getCellY(rank, flipped) + (this.cellSize - font.lineHeight) / 2;
                guiGraphics.drawString(font, label, x, y, outColor, false);
            }
            return;
        }

        int bottomRank = flipped ? 7 : 0;
        int leftFile = flipped ? 7 : 0;
        float scale = this.cellSize >= 32 ? 0.62f : 0.55f;

        for (int file = 0; file < 8; file++) {
            String label = String.valueOf((char) ('a' + file));
            boolean isLight = (file + bottomRank) % 2 != 0;
            int color = isLight ? theme.getDarkSquare() : theme.getLightSquare();

            float drawX = getCellX(file, flipped) + this.cellSize - 1.0f - font.width(label) * scale;
            float drawY = getCellY(bottomRank, flipped) + this.cellSize - 1.0f - (font.lineHeight - 1) * scale;

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(drawX, drawY, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawString(font, label, 0, 0, color, false);
            guiGraphics.pose().popPose();
        }

        for (int rank = 0; rank < 8; rank++) {
            String label = String.valueOf((char) ('1' + rank));
            boolean isLight = (leftFile + rank) % 2 != 0;
            int color = isLight ? theme.getDarkSquare() : theme.getLightSquare();

            float drawX = getCellX(leftFile, flipped) + 1.0f;
            float drawY = getCellY(rank, flipped) + 1.0f;

            guiGraphics.pose().pushPose();
            guiGraphics.pose().translate(drawX, drawY, 0.0f);
            guiGraphics.pose().scale(scale, scale, 1.0f);
            guiGraphics.drawString(font, label, 0, 0, color, false);
            guiGraphics.pose().popPose();
        }
    }

    private void renderArrows(GuiGraphics guiGraphics, ChessGameState gameState, int mouseX, int mouseY) {
        if (this.drawnArrows.isEmpty() && !(this.rmbDragging && this.rmbStartSquare != null)) {
            return;
        }
        boolean flipped = gameState.shouldFlipBoard();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        for (BoardArrow arrow : this.drawnArrows) {
            drawBoardArrow(guiGraphics, arrow.from(), arrow.to(), flipped, 1.0f, 0.67f, 0.0f, 0.80f);
        }

        if (this.rmbDragging && this.rmbStartSquare != null) {
            Square hover = getSquareAt(mouseX, mouseY, gameState);
            if (hover != null && hover != this.rmbStartSquare) {
                drawBoardArrow(guiGraphics, this.rmbStartSquare, hover, flipped, 1.0f, 0.67f, 0.0f, 0.55f);
            }
        }

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private void drawBoardArrow(
            GuiGraphics guiGraphics, Square from, Square to, boolean flipped,
            float r, float g, float b, float alpha
    ) {
        int fromFile = from.getFile().ordinal();
        int fromRank = from.getRank().ordinal();
        int toFile = to.getFile().ordinal();
        int toRank = to.getRank().ordinal();

        float x1 = getCellX(fromFile, flipped) + this.cellSize * 0.5f;
        float y1 = getCellY(fromRank, flipped) + this.cellSize * 0.5f;
        float x2 = getCellX(toFile, flipped) + this.cellSize * 0.5f;
        float y2 = getCellY(toRank, flipped) + this.cellSize * 0.5f;

        int shaftT = Math.max(4, (Math.round(this.cellSize * 0.22f) / 2) * 2);
        int headW = Math.max(10, (Math.round(this.cellSize * 0.50f) / 2) * 2);
        int headL = Math.max(8, Math.round(this.cellSize * 0.42f));
        float startOffset = this.cellSize * 0.16f;
        float endInset = this.cellSize * 0.08f;

        RenderSystem.setShaderColor(r, g, b, alpha);

        int df = Math.abs(toFile - fromFile);
        int dr = Math.abs(toRank - fromRank);
        if ((df == 1 && dr == 2) || (df == 2 && dr == 1)) {
            float elbowX = (df == 2) ? x2 : x1;
            float elbowY = (df == 2) ? y1 : y2;

            float d1x = elbowX - x1, d1y = elbowY - y1;
            float len1 = (float) Math.hypot(d1x, d1y);
            float u1x = d1x / len1, u1y = d1y / len1;
            float halfT = shaftT * 0.5f;

            drawArrowShaftSegment(guiGraphics, x1 + u1x * startOffset, y1 + u1y * startOffset,
                    Math.max(2.0f, len1 - startOffset - halfT), shaftT, (float) Math.toDegrees(Math.atan2(u1y, u1x)));
            drawArrowShaftSegment(guiGraphics, elbowX - halfT, elbowY, shaftT, shaftT, 0.0f);

            float d2x = x2 - elbowX, d2y = y2 - elbowY;
            float len2 = (float) Math.hypot(d2x, d2y);
            float u2x = d2x / len2, u2y = d2y / len2;
            float angle2 = (float) Math.toDegrees(Math.atan2(u2y, u2x));
            float seg2StartX = elbowX + u2x * halfT, seg2StartY = elbowY + u2y * halfT;
            float seg2Len = Math.max(2.0f, len2 - halfT - endInset - headL);
            drawArrowShaftSegment(guiGraphics, seg2StartX, seg2StartY, seg2Len, shaftT, angle2);
            drawArrowHead(guiGraphics, seg2StartX + u2x * seg2Len, seg2StartY + u2y * seg2Len, headL, headW, angle2);
            return;
        }

        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0f) {
            return;
        }
        float ux = dx / len, uy = dy / len;
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        float startX = x1 + ux * startOffset, startY = y1 + uy * startOffset;
        float shaftLen = Math.max(2.0f, len - startOffset - endInset - headL);

        drawArrowShaftSegment(guiGraphics, startX, startY, shaftLen, shaftT, angle);
        drawArrowHead(guiGraphics, startX + ux * shaftLen, startY + uy * shaftLen, headL, headW, angle);
    }

    private static void drawArrowShaftSegment(GuiGraphics guiGraphics, float startX, float startY, float length, int thickness, float angleDegrees) {
        int lenInt = Math.max(1, Math.round(length));
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(startX, startY, 0.0f);
        if (angleDegrees != 0.0f) {
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(angleDegrees));
        }
        guiGraphics.blit(ChessHighlightTextures.getArrowShaft(), 0, -thickness / 2, 0, 0, lenInt, thickness, lenInt, thickness);
        guiGraphics.pose().popPose();
    }

    private static void drawArrowHead(GuiGraphics guiGraphics, float baseX, float baseY, int headLength, int headWidth, float angleDegrees) {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(baseX, baseY, 0.0f);
        if (angleDegrees != 0.0f) {
            guiGraphics.pose().mulPose(Axis.ZP.rotationDegrees(angleDegrees));
        }
        guiGraphics.blit(ChessHighlightTextures.getArrowHead(), 0, -headWidth / 2, 0, 0, headLength, headWidth, headLength, headWidth);
        guiGraphics.pose().popPose();
    }

    private void renderDraggedPiece(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        int baseMaxSize = Math.max(6, Math.round(this.cellSize * getPieceScaleFactor(this.pressedPiece.getPieceType())));
        float mult = ChessConfig.get().getDragScaleMultiplier();
        int draggedMaxSize = Math.round(baseMaxSize * mult);
        int draggedBoxSize = Math.round(this.cellSize * mult);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(this.pressedPiece),
                mouseX - draggedBoxSize / 2, mouseY - draggedBoxSize / 2, draggedBoxSize, draggedMaxSize);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();
    }

    private void renderPlayerCard(
            GuiGraphics guiGraphics, Font font, ChessGameState gameState,
            Side side, int x, int y, int width, CaptureSummary summary
    ) {
        Board board = gameState.getBoard();
        boolean activeTurn = !gameState.isGameOver() && board.getSideToMove() == side;
        int borderColor = activeTurn ? ChessScreen.COLOR_ACTIVE_BORDER : ChessScreen.COLOR_PANEL_BORDER;

        guiGraphics.fill(x - 1, y - 1, x + width + 1, y + ChessScreen.CARD_HEIGHT + 1, borderColor);
        guiGraphics.fill(x, y, x + width, y + ChessScreen.CARD_HEIGHT, ChessScreen.COLOR_PANEL_BG);

        int avatarSize = 18;
        int avatarX = x + 3;
        int avatarY = y + (ChessScreen.CARD_HEIGHT - avatarSize) / 2;

        CardIdentity identity = resolveCardIdentity(gameState, side);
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
            int clockBoxW = Math.max(32, font.width(clockStr) + 10);
            int clockBoxH = ChessScreen.CARD_HEIGHT - 6;
            int clockBoxX = x + width - clockBoxW - 3;
            int clockBoxY = y + 3;

            boolean lowTime = remainingMs >= 0L && remainingMs < 10_000L;
            int clockBg, clockBorder, clockText;
            if (activeTurn && lowTime) {
                clockBg = 0xFF5C1E1E; clockBorder = 0xFFE04B4B; clockText = 0xFFFFD6D6;
            } else if (activeTurn) {
                clockBg = 0xFF283822; clockBorder = ChessScreen.COLOR_ACTIVE_BORDER; clockText = 0xFFFFFFFF;
            } else {
                clockBg = ChessScreen.COLOR_PANEL_DARK; clockBorder = ChessScreen.COLOR_PANEL_BORDER;
                clockText = lowTime ? 0xFFE57373 : ChessScreen.COLOR_MUTED;
            }

            guiGraphics.fill(clockBoxX - 1, clockBoxY - 1, clockBoxX + clockBoxW + 1, clockBoxY + clockBoxH + 1, clockBorder);
            guiGraphics.fill(clockBoxX, clockBoxY, clockBoxX + clockBoxW, clockBoxY + clockBoxH, clockBg);
            guiGraphics.drawCenteredString(font, clockStr, clockBoxX + clockBoxW / 2,
                    clockBoxY + (clockBoxH - font.lineHeight) / 2 + 1, clockText);
            rightReserve = clockBoxW + 8;
        } else if (activeTurn) {
            guiGraphics.fill(x + width - 8, y + 4, x + width - 4, y + 8, ChessScreen.COLOR_ACTIVE_BORDER);
        }

        int textX = avatarX + avatarSize + 5;
        int maxTextWidth = width - (textX - x) - rightReserve;
        String nameStr = font.plainSubstrByWidth(identity.displayName().getString(), Math.max(24, maxTextWidth));
        guiGraphics.drawString(font, nameStr, textX, y + 3, ChessScreen.COLOR_INFO, false);

        List<Piece> capturedByThisSide = side == Side.WHITE ? summary.capturedBlack() : summary.capturedWhite();
        int advantage = side == Side.WHITE ? summary.whiteAdvantage() : -summary.whiteAdvantage();
        renderCardCapturedRow(guiGraphics, font, capturedByThisSide, advantage, textX, y + 13, maxTextWidth);
    }

    private static void renderCardCapturedRow(
            GuiGraphics guiGraphics, Font font,
            List<Piece> capturedPieces, int advantage, int x, int y, int maxWidth
    ) {
        int iconBox = 9;
        int iconMax = 7;
        String advText = advantage > 0 ? ("+" + advantage) : "";
        int advWidth = advText.isEmpty() ? 0 : font.width(advText) + 3;

        int curX = x;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        for (Piece piece : capturedPieces) {
            if (curX + iconBox > x + maxWidth - advWidth) {
                break;
            }
            ChessUiHelper.drawPieceFitted(guiGraphics, PieceTextures.get(piece), curX, y, iconBox, iconMax);
            curX += iconBox;
        }
        RenderSystem.disableBlend();

        if (!advText.isEmpty()) {
            guiGraphics.drawString(font, advText, curX + 2, y, 0xFF9CE359, false);
        }
    }

    private static CardIdentity resolveCardIdentity(ChessGameState gameState, Side side) {
        Minecraft mc = Minecraft.getInstance();
        UUID localUuid = mc.player != null ? mc.player.getUUID() : null;
        String localName = mc.player != null
                ? mc.player.getScoreboardName()
                : Component.translatable("gui.twodchessmod.player_you").getString();
        ChessGameState.GameMode mode = gameState.getMode();

        if (mode == ChessGameState.GameMode.VS_BOT) {
            if (side == gameState.getHumanSide()) {
                return new CardIdentity(Component.literal(localName), false, ChessUiHelper.resolvePlayerSkin(localUuid, localName));
            }
            BotDifficulty diff = gameState.getDifficulty();
            Component botName = Component.translatable("gui.twodchessmod.bot_name",
                    Component.translatable(diff.getTranslationKey()), diff.getEloLabel());
            return new CardIdentity(botName, true, DefaultPlayerSkin.getDefaultTexture());
        }

        if (mode == ChessGameState.GameMode.ONLINE) {
            if (!gameState.isOnlineMatchActive()) {
                if (side == Side.WHITE) {
                    return new CardIdentity(Component.literal(localName), false, ChessUiHelper.resolvePlayerSkin(localUuid, localName));
                }
                return new CardIdentity(Component.literal("—"), false, DefaultPlayerSkin.getDefaultTexture());
            }
            if (gameState.isSpectating()) {
                String name = (side == Side.WHITE) ? gameState.getOnlineWhiteName() : gameState.getOnlineBlackName();
                UUID uuid = (side == Side.WHITE) ? gameState.getOnlineWhiteUuid() : gameState.getOnlineBlackUuid();
                return new CardIdentity(Component.literal(name), false, ChessUiHelper.resolvePlayerSkin(uuid, name));
            }
            if (side == gameState.getOnlineMySide()) {
                return new CardIdentity(Component.literal(localName), false, ChessUiHelper.resolvePlayerSkin(localUuid, localName));
            }
            String opp = gameState.getOnlineOpponentName();
            return new CardIdentity(Component.literal(opp), false, ChessUiHelper.resolvePlayerSkin(null, opp));
        }

        if (side == Side.WHITE) {
            return new CardIdentity(Component.literal(localName), false, ChessUiHelper.resolvePlayerSkin(localUuid, localName));
        }
        return new CardIdentity(Component.translatable("gui.twodchessmod.player_two"), false, DefaultPlayerSkin.getDefaultTexture());
    }

    private static void drawBotAvatar(GuiGraphics guiGraphics, int x, int y, int size) {
        guiGraphics.fill(x, y, x + size, y + size, ChessScreen.COLOR_PANEL_DARK);
        guiGraphics.fill(x, y, x + size, y + 1, ChessScreen.COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x, y + size - 1, x + size, y + size, ChessScreen.COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x, y, x + 1, y + size, ChessScreen.COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x + size - 1, y, x + size, y + size, ChessScreen.COLOR_ACTIVE_BORDER);

        int cx = x + size / 2;
        guiGraphics.fill(cx - 1, y + 2, cx + 1, y + 4, ChessScreen.COLOR_ACTIVE_BORDER);
        guiGraphics.fill(x + 4, y + 5, x + size - 4, y + size - 4, 0xFF4B5565);
        guiGraphics.fill(x + 5, y + 7, x + 8, y + 10, 0xFF9CE359);
        guiGraphics.fill(x + size - 8, y + 7, x + size - 5, y + 10, 0xFF9CE359);
        guiGraphics.fill(x + 6, y + 12, x + size - 6, y + 13, 0xFFD0D8E2);
    }

    private void renderBottomStatusBanner(GuiGraphics guiGraphics, Font font, ChessGameState gameState) {
        StatusBanner banner = resolveStatusBanner(gameState);
        int x = this.boardX;
        int y = this.statusBarY;
        int w = this.boardSize;
        int h = ChessScreen.STATUS_BAR_HEIGHT;

        guiGraphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, banner.borderColor());
        guiGraphics.fill(x, y, x + w, y + h, banner.bgColor());

        int textY = y + (h - font.lineHeight) / 2;
        guiGraphics.drawCenteredString(font, banner.text(), x + w / 2, textY, banner.textColor());
    }

    private static StatusBanner resolveStatusBanner(ChessGameState gameState) {
        int normalBg = ChessScreen.COLOR_PANEL_DARK, normalBorder = ChessScreen.COLOR_PANEL_BORDER, normalText = ChessScreen.COLOR_INFO;
        int checkBg = 0xF0681F1C, checkBorder = 0xFFFF4D4D, checkText = 0xFFFFE5E5;
        int winBg = 0xF01E4627, winBorder = 0xFF81B64C, winText = 0xFFE6FFD2;
        int loseBg = 0xF0521D1D, loseBorder = 0xFFE04B4B, loseText = 0xFFFFD6D6;
        int drawBg = 0xF04A3D1B, drawBorder = 0xFFD4A73A, drawText = 0xFFFFF1C7;
        int botBg = 0xF01D3248, botBorder = 0xFF4D94DB, botText = 0xFFD9EEFF;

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

            switch (MatchStatus.fromCode(endStatus)) {
                case TIMEOUT -> {
                    Component msg = Component.translatable("WHITE".equals(winner) ? "status.twodchessmod.timeout_white" : "status.twodchessmod.timeout_black");
                    return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
                }
                case RESIGN -> {
                    Component msg = Component.translatable("WHITE".equals(winner) ? "status.twodchessmod.resign_white" : "status.twodchessmod.resign_black");
                    return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
                }
                case DISCONNECT -> {
                    return new StatusBanner(Component.translatable("status.twodchessmod.disconnect_win"), winBg, winBorder, winText);
                }
                case CHECKMATE -> {
                    Component msg = Component.translatable("WHITE".equals(winner) ? "status.twodchessmod.checkmate_white" : "status.twodchessmod.checkmate_black");
                    return new StatusBanner(msg, playerWon ? winBg : loseBg, playerWon ? winBorder : loseBorder, playerWon ? winText : loseText);
                }
                case DRAW_AGREED -> {
                    return new StatusBanner(Component.translatable("status.twodchessmod.draw_agreed"), drawBg, drawBorder, drawText);
                }
                case STALEMATE, DRAW -> {
                    return new StatusBanner(Component.translatable("status.twodchessmod.draw"), drawBg, drawBorder, drawText);
                }
                case PLAYING -> {
                }
            }

            Board board = gameState.getBoard();
            if (spectating) {
                if (board.isKingAttacked()) {
                    Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                            ? "status.twodchessmod.turn_white_check" : "status.twodchessmod.turn_black_check");
                    return new StatusBanner(msg, checkBg, checkBorder, checkText);
                }
                Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                        ? "status.twodchessmod.turn_white" : "status.twodchessmod.turn_black");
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
            Component msg = Component.translatable(winnerSide == Side.WHITE ? "status.twodchessmod.resign_white" : "status.twodchessmod.resign_black");
            return gameState.getMode() == ChessGameState.GameMode.VS_BOT
                    ? new StatusBanner(msg, loseBg, loseBorder, loseText)
                    : new StatusBanner(msg, winBg, winBorder, winText);
        }

        if (gameState.isLocalTimedOut()) {
            Side winnerSide = gameState.getLocalTimedOutSide().flip();
            Component msg = Component.translatable(winnerSide == Side.WHITE ? "status.twodchessmod.timeout_white" : "status.twodchessmod.timeout_black");
            if (gameState.getMode() == ChessGameState.GameMode.VS_BOT && winnerSide != gameState.getHumanSide()) {
                return new StatusBanner(msg, loseBg, loseBorder, loseText);
            }
            return new StatusBanner(msg, winBg, winBorder, winText);
        }

        Board board = gameState.getBoard();
        if (board.isMated()) {
            Side winnerSide = board.getSideToMove().flip();
            Component msg = Component.translatable(winnerSide == Side.WHITE ? "status.twodchessmod.checkmate_white" : "status.twodchessmod.checkmate_black");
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
                    ? "status.twodchessmod.turn_white_check" : "status.twodchessmod.turn_black_check");
            return new StatusBanner(msg, checkBg, checkBorder, checkText);
        }

        Component msg = Component.translatable(board.getSideToMove() == Side.WHITE
                ? "status.twodchessmod.turn_white" : "status.twodchessmod.turn_black");
        return new StatusBanner(msg, normalBg, normalBorder, normalText);
    }

    private int[] getPromotionBoxBounds() {
        int promoCell = Math.max(20, this.cellSize);
        int pad = 4;
        int boxW = promoCell * 4 + pad * 2;
        int boxH = promoCell + pad * 2;
        int boxX = this.boardX + (this.boardSize - boxW) / 2;
        int boxY = this.boardY + (this.boardSize - boxH) / 2;
        return new int[]{boxX, boxY, boxW, boxH, promoCell, pad};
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
}