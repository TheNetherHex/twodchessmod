package io.github.hex00.twodchessmod.client;

import io.github.hex00.twodchessmod.network.PlayerListSyncS2CPayload;
import io.github.hex00.twodchessmod.network.RequestPlayerListC2SPayload;
import io.github.hex00.twodchessmod.network.SpectateRequestC2SPayload;
import io.github.hex00.twodchessmod.network.LeaveSpectateC2SPayload;
import io.github.hex00.twodchessmod.network.ChessSpectateStartS2CPayload;
import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;
import io.github.hex00.twodchessmod.TwoDChessMod;
import io.github.hex00.twodchessmod.chess.TimeControl;
import io.github.hex00.twodchessmod.network.ChessDrawOfferC2SPayload;
import io.github.hex00.twodchessmod.network.ChessDrawResponseC2SPayload;
import io.github.hex00.twodchessmod.network.ChessInviteC2SPayload;
import io.github.hex00.twodchessmod.network.ChessMoveC2SPayload;
import io.github.hex00.twodchessmod.network.ChessResignC2SPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import io.github.hex00.twodchessmod.network.ChessInviteResponseC2SPayload;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

public class ChessGameState {
    public enum GameMode {
        VS_BOT,
        LOCAL,
        ONLINE
    }

    public record MoveAnimation(Square from, Square to, Piece piece, long startNanos) {
    }

    public record Premove(Square from, Square to, PieceType promotion) {
    }

    private static final Square[][] SQUARES = new Square[8][8];

    static {
        for (int file = 0; file < 8; file++) {
            for (int rank = 0; rank < 8; rank++) {
                String name = "" + (char) ('A' + file) + (char) ('1' + rank);
                SQUARES[file][rank] = Square.valueOf(name);
            }
        }
    }

    private GameMode mode = GameMode.VS_BOT;
    private long stateVersion = 0;
    private boolean manualFlipped = false;

    // Локальная игра и игра против бота
    private Board localBoard;
    private Move localLastMove;
    private List<Move> localLegalMoves;
    private final List<String> localMoveHistory = new ArrayList<>();
    private final List<String> localSanHistory = new ArrayList<>();
    private final List<Move> localPlayedMoves = new ArrayList<>();
    private BotDifficulty difficulty;
    private Side humanSide = Side.WHITE;
    private int botGameId = 0;
    private boolean botThinking = false;
    private boolean localResigned = false;
    private Side localResignedSide = Side.WHITE;

    // Онлайн-партия
    private boolean onlineActive = false;
    private boolean onlineFinished = false;
    private Board onlineBoard = new Board();
    private Move onlineLastMove;
    private List<Move> onlineLegalMoves = List.of();
    private final List<String> onlineMoveHistory = new ArrayList<>();
    private final List<String> onlineSanHistory = new ArrayList<>();
    private String onlineOpponentName = "";
    private Side onlineMySide = Side.WHITE;
    private String onlineEndStatus = "";
    private String onlineWinnerSide = "";
    private boolean awaitingServerMove = false;
    private Move pendingOnlineMove;
    private boolean suppressNextOnlineAnimation = false;
    private Component onlineNotice;
    private long inviteGlobalUntilMs = 0L;
    private final Map<String, Long> inviteTargetUntilMs = new HashMap<>();
    private record IncomingInvite(UUID inviterUuid, String inviterName, long expiresAtClientMs) {
    }

    private final Map<UUID, IncomingInvite> incomingInvites = new HashMap<>();
    private String lastOptimisticInviteTarget = "";

    // Контроль времени и предложение ничьей в онлайне
    private TimeControl selectedTimeControl = TimeControl.UNLIMITED;
    private TimeControl localGameTimeControl = TimeControl.UNLIMITED;
    private String onlinePgnTimeControl = "-";
    private boolean onlineTimed = false;
    private boolean onlineLowTimePlayed = false;
    private long onlineWhiteTimeMs = 0L;
    private long onlineBlackTimeMs = 0L;
    private long onlineClockSyncNanos = 0L;
    private String incomingDrawOfferFrom = "";
    private boolean drawOfferSent = false;

    // Спектатор и кэш списка игроков сервера
    private boolean onlineSpectating = false;
    private String onlineWhiteName = "";
    private UUID onlineWhiteUuid = null;
    private String onlineBlackName = "";
    private UUID onlineBlackUuid = null;
    private final List<PlayerListSyncS2CPayload.PlayerEntry> serverPlayers = new ArrayList<>();
    private final Set<UUID> serverModdedPlayers = new HashSet<>();

    // Локальный контроль времени (vs Bot / Local 2P)
    private boolean localTimed = false;
    private boolean localLowTimeWhitePlayed = false;
    private boolean localLowTimeBlackPlayed = false;
    private long localWhiteTimeMs = 0L;
    private long localBlackTimeMs = 0L;
    private long localIncrementMs = 0L;
    private long localClockLastTickNanos = 0L;
    private boolean localTimedOut = false;
    private Side localTimedOutSide = Side.WHITE;

    // Анимация и премувы
    private MoveAnimation activeAnimation;
    private final List<Premove> premoveQueue = new ArrayList<>();

    public ChessGameState() {
        this.difficulty = ChessConfig.get().getBotDifficulty();
        resetLocal();
    }

    public void resetLocal() {
        this.botGameId++;
        this.botThinking = false;
        this.localResigned = false;
        this.localTimedOut = false;
        initLocalClocks();

        this.localBoard = new Board();
        this.localLastMove = null;
        this.localLegalMoves = List.copyOf(this.localBoard.legalMoves());
        this.localMoveHistory.clear();
        this.localSanHistory.clear();
        this.localPlayedMoves.clear();
        this.activeAnimation = null;
        if (this.mode != GameMode.ONLINE) {
            this.premoveQueue.clear();
        }
        this.stateVersion++;
        maybeTriggerBotMove();
    }

    public void setMode(GameMode target) {
        if (target == null || target == this.mode) {
            return;
        }
        this.mode = target;
        this.onlineNotice = null;
        this.activeAnimation = null;
        this.premoveQueue.clear();
        this.stateVersion++;
        if (this.mode == GameMode.VS_BOT) {
            maybeTriggerBotMove();
        }
    }

    public void setDifficulty(BotDifficulty difficulty) {
        if (difficulty == null) {
            return;
        }
        this.difficulty = difficulty;
        ChessConfig.get().setBotDifficulty(this.difficulty);
        this.stateVersion++;
    }

    public void setSelectedTimeControl(TimeControl tc) {
        if (tc == null || tc == this.selectedTimeControl) {
            return;
        }
        this.selectedTimeControl = tc;
        if (mode != GameMode.ONLINE && !isLocalGameOver() && localMoveHistory.isEmpty() && !botThinking) {
            initLocalClocks();
        }
        this.stateVersion++;
    }

    public TimeControl getSelectedTimeControl() {
        return selectedTimeControl;
    }

    private void initLocalClocks() {
        TimeControl tc = this.selectedTimeControl != null ? this.selectedTimeControl : TimeControl.UNLIMITED;
        this.localLowTimeWhitePlayed = false;
        this.localLowTimeBlackPlayed = false;
        this.localGameTimeControl = tc;
        this.localTimed = tc.isTimed();
        if (this.localTimed) {
            this.localWhiteTimeMs = tc.getInitialTimeMs();
            this.localBlackTimeMs = tc.getInitialTimeMs();
            this.localIncrementMs = tc.getIncrementMs();
        } else {
            this.localWhiteTimeMs = 0L;
            this.localBlackTimeMs = 0L;
            this.localIncrementMs = 0L;
        }
        this.localClockLastTickNanos = System.nanoTime();
    }

    public void onLocalScreenOpened() {
        this.localClockLastTickNanos = System.nanoTime();
    }

    public void tickClocks() {
        if (mode == GameMode.ONLINE) {
            if (!onlineActive || !onlineTimed || onlineFinished || onlineSpectating) {
                return;
            }
            if (onlineBoard.getSideToMove() == onlineMySide && !onlineLowTimePlayed) {
                long rem = getOnlineRemainingTimeMs(onlineMySide);
                if (rem > 0L && rem < 10_000L) {
                    onlineLowTimePlayed = true;
                    ChessSounds.playLowTime();
                }
            }
            return;
        }
        tickLocalClock();
    }

    public void tickLocalClock() {
        if (mode == GameMode.ONLINE || !localTimed || isLocalGameOver()) {
            return;
        }
        long now = System.nanoTime();
        if (localMoveHistory.isEmpty() && !botThinking) {
            this.localClockLastTickNanos = now;
            return;
        }
        if (this.localClockLastTickNanos <= 0L) {
            this.localClockLastTickNanos = now;
            return;
        }
        long elapsedMs = (now - this.localClockLastTickNanos) / 1_000_000L;
        if (elapsedMs <= 0L) {
            return;
        }
        this.localClockLastTickNanos += elapsedMs * 1_000_000L;

        Side activeSide = localBoard.getSideToMove();
        if (activeSide == Side.WHITE) {
            this.localWhiteTimeMs = Math.max(0L, this.localWhiteTimeMs - elapsedMs);
            if (activeSide == Side.WHITE) {
                this.localWhiteTimeMs = Math.max(0L, this.localWhiteTimeMs - elapsedMs);
                if (!localLowTimeWhitePlayed && this.localWhiteTimeMs > 0L && this.localWhiteTimeMs < 10_000L) {
                    localLowTimeWhitePlayed = true;
                    if (mode != GameMode.VS_BOT || humanSide == Side.WHITE) {
                        ChessSounds.playLowTime();
                    }
                }
                if (this.localWhiteTimeMs <= 0L) {
                    triggerLocalTimeout(Side.WHITE);
                }
            } else {
                this.localBlackTimeMs = Math.max(0L, this.localBlackTimeMs - elapsedMs);
                if (!localLowTimeBlackPlayed && this.localBlackTimeMs > 0L && this.localBlackTimeMs < 10_000L) {
                    localLowTimeBlackPlayed = true;
                    if (mode != GameMode.VS_BOT || humanSide == Side.BLACK) {
                        ChessSounds.playLowTime();
                    }
                }
                if (this.localBlackTimeMs <= 0L) {
                    triggerLocalTimeout(Side.BLACK);
                }
            }
            if (this.localWhiteTimeMs <= 0L) {
                triggerLocalTimeout(Side.WHITE);
            }
        } else {
            this.localBlackTimeMs = Math.max(0L, this.localBlackTimeMs - elapsedMs);
            if (activeSide == Side.WHITE) {
                this.localWhiteTimeMs = Math.max(0L, this.localWhiteTimeMs - elapsedMs);
                if (!localLowTimeWhitePlayed && this.localWhiteTimeMs > 0L && this.localWhiteTimeMs < 10_000L) {
                    localLowTimeWhitePlayed = true;
                    if (mode != GameMode.VS_BOT || humanSide == Side.WHITE) {
                        ChessSounds.playLowTime();
                    }
                }
                if (this.localWhiteTimeMs <= 0L) {
                    triggerLocalTimeout(Side.WHITE);
                }
            } else {
                this.localBlackTimeMs = Math.max(0L, this.localBlackTimeMs - elapsedMs);
                if (!localLowTimeBlackPlayed && this.localBlackTimeMs > 0L && this.localBlackTimeMs < 10_000L) {
                    localLowTimeBlackPlayed = true;
                    if (mode != GameMode.VS_BOT || humanSide == Side.BLACK) {
                        ChessSounds.playLowTime();
                    }
                }
                if (this.localBlackTimeMs <= 0L) {
                    triggerLocalTimeout(Side.BLACK);
                }
            }
            if (this.localBlackTimeMs <= 0L) {
                triggerLocalTimeout(Side.BLACK);
            }
        }
    }

    private void triggerLocalTimeout(Side flaggedSide) {
        this.botGameId++;
        this.botThinking = false;
        this.premoveQueue.clear();
        this.activeAnimation = null;
        this.localTimedOut = true;
        this.localTimedOutSide = flaggedSide;
        if (mode == GameMode.VS_BOT && flaggedSide == humanSide) {
            ChessSounds.playDefeat();
        } else {
            ChessSounds.playVictory();
        }
        this.stateVersion++;
    }

    public boolean isLocalTimed() {
        return mode != GameMode.ONLINE && localTimed;
    }

    public boolean isLocalTimedOut() {
        return localTimedOut;
    }

    public Side getLocalTimedOutSide() {
        return localTimedOutSide;
    }

    public long getRemainingTimeMs(Side side) {
        if (mode == GameMode.ONLINE) {
            return getOnlineRemainingTimeMs(side);
        }
        if (!localTimed) {
            return -1L;
        }
        return side == Side.WHITE ? Math.max(0L, localWhiteTimeMs) : Math.max(0L, localBlackTimeMs);
    }

    public void setHumanSide(Side side) {
        if (side == null || side == this.humanSide) {
            return;
        }
        this.humanSide = side;
        this.manualFlipped = false;
        resetLocal();
    }

    public boolean canUndoLocalMove() {
        if (mode == GameMode.ONLINE || isLocalGameOver()) {
            return false;
        }
        if (mode == GameMode.LOCAL) {
            return !localPlayedMoves.isEmpty();
        }
        if (botThinking) {
            return !localPlayedMoves.isEmpty();
        }
        if (localBoard.getSideToMove() == humanSide) {
            return localPlayedMoves.size() >= 2;
        }
        return !localPlayedMoves.isEmpty();
    }

    public boolean undoLocalMove() {
        if (!canUndoLocalMove()) {
            return false;
        }
        int steps;
        if (mode == GameMode.LOCAL) {
            steps = 1;
        } else if (botThinking) {
            this.botGameId++;
            this.botThinking = false;
            steps = 1;
        } else {
            steps = (localBoard.getSideToMove() == humanSide) ? 2 : 1;
        }

        for (int i = 0; i < steps && !localPlayedMoves.isEmpty(); i++) {
            localBoard.undoMove();
            localPlayedMoves.remove(localPlayedMoves.size() - 1);
            localMoveHistory.remove(localMoveHistory.size() - 1);
            localSanHistory.remove(localSanHistory.size() - 1);
        }

        this.localLastMove = localPlayedMoves.isEmpty() ? null : localPlayedMoves.get(localPlayedMoves.size() - 1);
        this.localLegalMoves = List.copyOf(this.localBoard.legalMoves());
        this.activeAnimation = null;
        this.premoveQueue.clear();
        this.localClockLastTickNanos = System.nanoTime();
        this.stateVersion++;
        return true;
    }

    public boolean canCopyMoves() {
        return mode != GameMode.ONLINE || !onlineActive || onlineFinished;
    }

    public String buildPgn() {
        Minecraft mc = Minecraft.getInstance();
        String selfName = mc.player != null ? mc.player.getScoreboardName() : "Player";
        String whiteName;
        String blackName;
        String result = "*";

        if (mode == GameMode.ONLINE) {
            if (onlineSpectating) {
                whiteName = onlineWhiteName.isEmpty() ? "White" : onlineWhiteName;
                blackName = onlineBlackName.isEmpty() ? "Black" : onlineBlackName;
            } else {
                whiteName = (onlineMySide == Side.WHITE) ? selfName : (onlineOpponentName.isEmpty() ? "Opponent" : onlineOpponentName);
                blackName = (onlineMySide == Side.BLACK) ? selfName : (onlineOpponentName.isEmpty() ? "Opponent" : onlineOpponentName);
            }
            if (onlineFinished) {
                if ("WHITE".equals(onlineWinnerSide)) {
                    result = "1-0";
                } else if ("BLACK".equals(onlineWinnerSide)) {
                    result = "0-1";
                } else {
                    result = "1/2-1/2";
                }
            }
        } else {
            if (mode == GameMode.VS_BOT) {
                String botLabel = "Bot " + difficulty.name() + " (" + difficulty.getEloLabel() + ")";
                whiteName = (humanSide == Side.WHITE) ? selfName : botLabel;
                blackName = (humanSide == Side.BLACK) ? selfName : botLabel;
            } else {
                whiteName = selfName;
                blackName = "Player 2";
            }

            if (localResigned) {
                result = (localResignedSide == Side.WHITE) ? "0-1" : "1-0";
            } else if (localTimedOut) {
                result = (localTimedOutSide == Side.WHITE) ? "0-1" : "1-0";
            } else if (localBoard.isMated()) {
                result = (localBoard.getSideToMove() == Side.WHITE) ? "0-1" : "1-0";
            } else if (localBoard.isStaleMate() || localBoard.isDraw()) {
                result = "1/2-1/2";
            }
        }

        String timeControlTag = (mode == GameMode.ONLINE)
                ? onlinePgnTimeControl
                : (localTimed ? localGameTimeControl.toPgnTagValue() : "-");

        StringBuilder sb = new StringBuilder();
        sb.append("[Event \"2D Chess Mod\"]\n");
        sb.append("[White \"").append(whiteName.replace("\"", "'")).append("\"]\n");
        sb.append("[Black \"").append(blackName.replace("\"", "'")).append("\"]\n");
        sb.append("[TimeControl \"").append(timeControlTag).append("\"]\n");
        sb.append("[Result \"").append(result).append("\"]\n\n");

        List<String> sans = (mode == GameMode.ONLINE) ? onlineSanHistory : localSanHistory;
        for (int i = 0; i < sans.size(); i += 2) {
            int moveNum = (i / 2) + 1;
            sb.append(moveNum).append(". ").append(sans.get(i));
            if (i + 1 < sans.size()) {
                sb.append(' ').append(sans.get(i + 1));
            }
            sb.append(' ');
        }
        sb.append(result);
        return sb.toString().trim();
    }

    public void toggleManualFlip() {
        this.manualFlipped = !this.manualFlipped;
        this.activeAnimation = null;
        this.stateVersion++;
    }

    public boolean isOnlineSupportedOnServer() {
        return ClientPlayNetworking.canSend(ChessInviteC2SPayload.TYPE);
    }

    public void addIncomingInvite(UUID inviterUuid, String inviterName, long ttlMs) {
        if (inviterUuid == null || inviterName == null || inviterName.isBlank()) {
            return;
        }
        long expiresAt = System.currentTimeMillis() + Math.max(1_000L, ttlMs);
        this.incomingInvites.put(inviterUuid, new IncomingInvite(inviterUuid, inviterName, expiresAt));
        this.stateVersion++;
    }

    public void removeIncomingInvite(UUID inviterUuid) {
        if (inviterUuid != null && this.incomingInvites.remove(inviterUuid) != null) {
            this.stateVersion++;
        }
    }

    public void clearIncomingInvites() {
        if (!this.incomingInvites.isEmpty()) {
            this.incomingInvites.clear();
            this.stateVersion++;
        }
    }

    public boolean hasIncomingInviteFrom(UUID uuid, String name) {
        if (this.incomingInvites.isEmpty()) {
            return false;
        }
        long now = System.currentTimeMillis();
        this.incomingInvites.entrySet().removeIf(e -> e.getValue().expiresAtClientMs() <= now);
        if (uuid != null && this.incomingInvites.containsKey(uuid)) {
            return true;
        }
        if (name != null && !name.isBlank()) {
            for (IncomingInvite inv : this.incomingInvites.values()) {
                if (inv.inviterName().equalsIgnoreCase(name)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void acceptInvite(String inviterName) {
        if (!isOnlineSupportedOnServer() || inviterName == null || inviterName.isBlank()) {
            return;
        }
        String trimmed = inviterName.trim();
        this.incomingInvites.values().removeIf(inv -> inv.inviterName().equalsIgnoreCase(trimmed));
        this.stateVersion++;
        if (ClientPlayNetworking.canSend(ChessInviteResponseC2SPayload.TYPE)) {
            ClientPlayNetworking.send(new ChessInviteResponseC2SPayload(trimmed, true));
        }
    }

    public void sendInvite(String targetName) {
        if (!isOnlineSupportedOnServer()) {
            this.onlineNotice = Component.translatable("gui.twodchessmod.online_not_supported");
            this.stateVersion++;
            return;
        }
        String trimmed = targetName == null ? "" : targetName.trim();
        if (trimmed.isEmpty()) {
            this.onlineNotice = Component.translatable("message.twodchessmod.enter_nickname");
            this.stateVersion++;
            return;
        }
        if (getInviteCooldownSeconds(trimmed) > 0) {
            return;
        }
        long now = System.currentTimeMillis();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        this.lastOptimisticInviteTarget = lower;
        this.inviteGlobalUntilMs = now + 5_000L;
        this.inviteTargetUntilMs.put(lower, now + 25_000L);

        this.onlineNotice = null;
        this.stateVersion++;
        ClientPlayNetworking.send(new ChessInviteC2SPayload(trimmed, this.selectedTimeControl.getId()));
    }

    public boolean isTargetOnInviteCooldown(String targetName) {
        if (targetName == null || targetName.isBlank()) {
            return false;
        }
        Long until = this.inviteTargetUntilMs.get(targetName.trim().toLowerCase(Locale.ROOT));
        return until != null && until > System.currentTimeMillis();
    }

    public int getInviteCooldownSeconds(String targetName) {
        long now = System.currentTimeMillis();
        long remainMs = Math.max(0L, this.inviteGlobalUntilMs - now);
        if (targetName != null && !targetName.isBlank()) {
            Long until = this.inviteTargetUntilMs.get(targetName.trim().toLowerCase(Locale.ROOT));
            if (until != null) {
                remainMs = Math.max(remainMs, until - now);
            }
        }
        return remainMs > 0L ? (int) ((remainMs + 999L) / 1000L) : 0;
    }

    public void handleServerError(String translationKey) {
        if (!"message.twodchessmod.invite_cooldown".equals(translationKey) && !this.lastOptimisticInviteTarget.isEmpty()) {
            this.inviteGlobalUntilMs = 0L;
            this.inviteTargetUntilMs.remove(this.lastOptimisticInviteTarget);
            this.lastOptimisticInviteTarget = "";
            this.stateVersion++;
        }
    }

    public void sendResign() {
        if (!onlineActive || onlineFinished || onlineSpectating || !ClientPlayNetworking.canSend(ChessResignC2SPayload.TYPE)) {
            return;
        }
        this.premoveQueue.clear();
        this.pendingOnlineMove = null;
        this.incomingDrawOfferFrom = "";
        this.drawOfferSent = false;
        this.onlineFinished = true;
        this.onlineEndStatus = "RESIGN";
        this.onlineWinnerSide = (this.onlineMySide == Side.WHITE) ? "BLACK" : "WHITE";
        ChessSounds.playDefeat();
        this.stateVersion++;
        ClientPlayNetworking.send(new ChessResignC2SPayload());
    }

    public void sendDrawOffer() {
        if (!onlineActive || onlineFinished || onlineSpectating || drawOfferSent
                || !ClientPlayNetworking.canSend(ChessDrawOfferC2SPayload.TYPE)) {
            return;
        }
        this.drawOfferSent = true;
        this.onlineNotice = null;
        this.stateVersion++;
        ClientPlayNetworking.send(new ChessDrawOfferC2SPayload());
    }

    public void respondToDrawOffer(boolean accept) {
        if (!onlineActive || onlineFinished || onlineSpectating || incomingDrawOfferFrom.isEmpty()
                || !ClientPlayNetworking.canSend(ChessDrawResponseC2SPayload.TYPE)) {
            return;
        }
        this.incomingDrawOfferFrom = "";
        this.stateVersion++;
        ClientPlayNetworking.send(new ChessDrawResponseC2SPayload(accept));
    }

    public void setIncomingDrawOffer(String senderName) {
        if (!onlineActive || onlineFinished) {
            this.incomingDrawOfferFrom = "";
            return;
        }
        String normalized = senderName == null ? "" : senderName.trim();
        this.incomingDrawOfferFrom = normalized;
        if (!normalized.isEmpty()) {
            this.drawOfferSent = false;
        }
        this.stateVersion++;
    }

    public void applyPlayerListSync(List<PlayerListSyncS2CPayload.PlayerEntry> players) {
        this.serverPlayers.clear();
        this.serverModdedPlayers.clear();
        if (players != null) {
            this.serverPlayers.addAll(players);
            for (PlayerListSyncS2CPayload.PlayerEntry entry : players) {
                if (entry.hasMod()) {
                    this.serverModdedPlayers.add(entry.uuid());
                }
            }
        }
        this.stateVersion++;
    }

    public void clearServerPlayerCache() {
        this.serverPlayers.clear();
        this.serverModdedPlayers.clear();
        this.stateVersion++;
    }

    public boolean hasServerModPlayer(UUID uuid) {
        return uuid != null && this.serverModdedPlayers.contains(uuid);
    }

    public List<PlayerListSyncS2CPayload.PlayerEntry> getServerPlayers() {
        return serverPlayers;
    }

    public void requestPlayerList() {
        if (ClientPlayNetworking.canSend(RequestPlayerListC2SPayload.TYPE)) {
            ClientPlayNetworking.send(new RequestPlayerListC2SPayload());
        }
    }

    public void requestSpectate(String targetName) {
        if (!isOnlineSupportedOnServer() || targetName == null || targetName.isBlank()) {
            return;
        }
        if (ClientPlayNetworking.canSend(SpectateRequestC2SPayload.TYPE)) {
            ClientPlayNetworking.send(new SpectateRequestC2SPayload(targetName.trim()));
        }
    }

    public void leaveSpectate() {
        if (onlineSpectating && ClientPlayNetworking.canSend(LeaveSpectateC2SPayload.TYPE)) {
            ClientPlayNetworking.send(new LeaveSpectateC2SPayload());
        }
        clearOnlineMatch();
        this.mode = GameMode.ONLINE;
        this.stateVersion++;
    }

    public void startSpectateMatch(ChessSpectateStartS2CPayload payload) {
        this.onlineLowTimePlayed = false;
        this.mode = GameMode.ONLINE;
        this.manualFlipped = false;
        this.onlineActive = true;
        this.onlineSpectating = true;
        this.onlineFinished = false;
        this.onlineMySide = Side.WHITE;
        this.onlineWhiteName = payload.whiteName();
        this.onlineWhiteUuid = payload.whiteUuid();
        this.onlineBlackName = payload.blackName();
        this.onlineBlackUuid = payload.blackUuid();
        this.onlineOpponentName = payload.blackName();
        this.onlineBoard = new Board();
        this.onlineBoard.loadFromFen(payload.fen());
        this.onlineLegalMoves = List.copyOf(this.onlineBoard.legalMoves());

        this.onlineLastMove = null;
        if (!payload.lastFrom().isEmpty() && !payload.lastTo().isEmpty()) {
            try {
                this.onlineLastMove = new Move(
                        Square.valueOf(payload.lastFrom().toUpperCase(Locale.ROOT)),
                        Square.valueOf(payload.lastTo().toUpperCase(Locale.ROOT))
                );
            } catch (IllegalArgumentException ignored) {
            }
        }

        this.onlineMoveHistory.clear();
        this.onlineMoveHistory.addAll(payload.moveHistory());
        this.onlineSanHistory.clear();
        this.onlineSanHistory.addAll(payload.sanHistory());
        this.onlineEndStatus = "";
        this.onlineWinnerSide = "";
        this.awaitingServerMove = false;
        this.pendingOnlineMove = null;
        this.suppressNextOnlineAnimation = false;
        this.onlineNotice = null;
        this.incomingDrawOfferFrom = "";
        this.drawOfferSent = false;
        updateOnlineClocks(payload.whiteTimeMs(), payload.blackTimeMs(), payload.incrementMs(), payload.lastMoveServerTimestamp());
        this.onlinePgnTimeControl = resolveSpectateTimeControlTag(
                payload.whiteTimeMs(), payload.blackTimeMs(), payload.incrementMs()
        );
        this.activeAnimation = null;
        this.premoveQueue.clear();
        this.stateVersion++;
    }

    public boolean isSpectating() {
        return mode == GameMode.ONLINE && onlineSpectating;
    }

    public String getOnlineWhiteName() {
        return onlineWhiteName;
    }

    public UUID getOnlineWhiteUuid() {
        return onlineWhiteUuid;
    }

    public String getOnlineBlackName() {
        return onlineBlackName;
    }

    public UUID getOnlineBlackUuid() {
        return onlineBlackUuid;
    }

    public void startOnlineMatch(
            String opponentName,
            Side mySide,
            String fen,
            long whiteTimeMs,
            long blackTimeMs,
            long incrementMs,
            long lastMoveServerTimestamp
    ) {
        this.onlineLowTimePlayed = false;
        this.mode = GameMode.ONLINE;
        this.manualFlipped = false;
        this.onlineActive = true;
        this.onlineFinished = false;
        this.onlineOpponentName = opponentName;
        this.onlineMySide = mySide;
        this.onlineSpectating = false;
        this.onlineWhiteName = "";
        this.onlineWhiteUuid = null;
        this.onlineBlackName = "";
        this.onlineBlackUuid = null;
        this.onlineBoard = new Board();
        this.onlineBoard.loadFromFen(fen);
        this.onlineLastMove = null;
        this.onlineLegalMoves = List.copyOf(this.onlineBoard.legalMoves());
        this.onlineMoveHistory.clear();
        this.onlineSanHistory.clear();
        this.onlineEndStatus = "";
        this.onlineWinnerSide = "";
        this.awaitingServerMove = false;
        this.pendingOnlineMove = null;
        this.suppressNextOnlineAnimation = false;
        this.onlineNotice = null;
        this.incomingDrawOfferFrom = "";
        this.drawOfferSent = false;
        updateOnlineClocks(whiteTimeMs, blackTimeMs, incrementMs, lastMoveServerTimestamp);
        this.onlinePgnTimeControl = whiteTimeMs > 0L
                ? ((whiteTimeMs / 1000L) + "+" + (incrementMs / 1000L))
                : "-";
        this.activeAnimation = null;
        this.premoveQueue.clear();
        this.stateVersion++;
    }

    public void applyOnlineUpdate(
            String fen,
            String lastFrom,
            String lastTo,
            String statusCode,
            String winnerSide,
            long whiteTimeMs,
            long blackTimeMs,
            long incrementMs,
            long lastMoveServerTimestamp
    ) {
        if (!onlineActive) {
            return;
        }

        boolean hasMove = lastFrom != null && !lastFrom.isEmpty() && lastTo != null && !lastTo.isEmpty();
        boolean isCapture = false;
        boolean isCastle = false;
        Piece movingPieceBefore = Piece.NONE;
        Square fromSq = Square.NONE;
        Square toSq = Square.NONE;

        if (hasMove) {
            try {
                fromSq = Square.valueOf(lastFrom.toUpperCase(Locale.ROOT));
                toSq = Square.valueOf(lastTo.toUpperCase(Locale.ROOT));
                movingPieceBefore = this.onlineBoard.getPiece(fromSq);
                isCapture = isCaptureMove(this.onlineBoard, fromSq, toSq);
                isCastle = movingPieceBefore.getPieceType() == PieceType.KING
                        && Math.abs(fromSq.getFile().ordinal() - toSq.getFile().ordinal()) == 2;
                this.onlineLastMove = new Move(fromSq, toSq);
            } catch (IllegalArgumentException ignored) {
                this.onlineLastMove = null;
                hasMove = false;
            }
        }

        Side sideBeforeUpdate = this.onlineBoard.getSideToMove();
        String prevFen = hasMove ? this.onlineBoard.getFen() : null;

        this.onlineBoard.loadFromFen(fen);
        this.onlineLegalMoves = List.copyOf(this.onlineBoard.legalMoves());
        this.awaitingServerMove = false;
        this.pendingOnlineMove = null;
        this.onlineNotice = null;
        this.drawOfferSent = false;
        this.incomingDrawOfferFrom = "";
        updateOnlineClocks(whiteTimeMs, blackTimeMs, incrementMs, lastMoveServerTimestamp);

        if (hasMove) {
            Piece pieceAfter = this.onlineBoard.getPiece(toSq);
            PieceType promoType = PieceType.NONE;
            if (movingPieceBefore.getPieceType() == PieceType.PAWN
                    && pieceAfter != Piece.NONE
                    && pieceAfter.getPieceType() != PieceType.PAWN) {
                promoType = pieceAfter.getPieceType();
            }

            boolean isCheck = this.onlineBoard.isKingAttacked();
            boolean isMate = this.onlineBoard.isMated();

            this.onlineMoveHistory.add(formatMoveNotation(
                    fromSq,
                    toSq,
                    promoType,
                    isCheck,
                    isMate
            ));

            Board prevBoard = new Board();
            prevBoard.loadFromFen(prevFen);
            Move sanMove = new Move(
                    fromSq,
                    toSq,
                    promoType == PieceType.NONE ? Piece.NONE : getPromotionPiece(sideBeforeUpdate, promoType)
            );
            this.onlineSanHistory.add(formatSan(prevBoard, sanMove, isCapture, isCheck, isMate));

            boolean skipAnim = false;
            if (!onlineSpectating && sideBeforeUpdate == onlineMySide && suppressNextOnlineAnimation) {
                skipAnim = true;
                suppressNextOnlineAnimation = false;
            }
            if (!skipAnim && pieceAfter != Piece.NONE && mode == GameMode.ONLINE && ChessConfig.get().getAnimationStyle() != ChessConfig.AnimationStyle.NONE) {
                this.activeAnimation = new MoveAnimation(fromSq, toSq, pieceAfter, System.nanoTime());
            }
        }

        boolean ended = !"PLAYING".equals(statusCode);
        if (ended) {
            boolean wasFinished = this.onlineFinished;
            this.onlineFinished = true;
            this.onlineEndStatus = statusCode;
            this.onlineWinnerSide = winnerSide == null ? "" : winnerSide;
            this.premoveQueue.clear();
            if (!wasFinished) {
                if ("STALEMATE".equals(statusCode) || "DRAW".equals(statusCode) || "DRAW_AGREED".equals(statusCode)) {
                    ChessSounds.playDraw();
                } else if (onlineSpectating
                        || (onlineMySide == Side.WHITE && "WHITE".equals(winnerSide))
                        || (onlineMySide == Side.BLACK && "BLACK".equals(winnerSide))) {
                    ChessSounds.playVictory();
                } else {
                    ChessSounds.playDefeat();
                }
            }
        } else {
            if (hasMove) {
                playOngoingMoveSound(this.onlineBoard, isCapture, isCastle);
            }
            if (this.onlineBoard.getSideToMove() == this.onlineMySide) {
                tryExecuteNextPremove();
            }
        }

        this.stateVersion++;
    }

    private void updateOnlineClocks(
            long whiteTimeMs,
            long blackTimeMs,
            long incrementMs,
            long lastMoveServerTimestamp
    ) {
        this.onlineTimed = whiteTimeMs > 0L || blackTimeMs > 0L || lastMoveServerTimestamp > 0L;
        this.onlineWhiteTimeMs = Math.max(0L, whiteTimeMs);
        this.onlineBlackTimeMs = Math.max(0L, blackTimeMs);
        this.onlineClockSyncNanos = System.nanoTime();
    }

    private static String resolveSpectateTimeControlTag(long whiteTimeMs, long blackTimeMs, long incrementMs) {
        long maxMs = Math.max(whiteTimeMs, blackTimeMs);
        if (maxMs <= 0L) {
            return "-";
        }
        for (TimeControl tc : TimeControl.values()) {
            if (tc.isTimed() && tc.getIncrementMs() == incrementMs && tc.getInitialTimeMs() >= maxMs) {
                return tc.toPgnTagValue();
            }
        }
        return (maxMs / 1000L) + "+" + (incrementMs / 1000L);
    }

    public boolean isOnlineTimed() {
        return onlineActive && onlineTimed;
    }

    public long getOnlineRemainingTimeMs(Side side) {
        if (!onlineActive || !onlineTimed) {
            return -1L;
        }
        long base = (side == Side.WHITE) ? onlineWhiteTimeMs : onlineBlackTimeMs;
        if (onlineFinished || onlineBoard.getSideToMove() != side) {
            return Math.max(0L, base);
        }
        long elapsedMs = Math.max(0L, (System.nanoTime() - onlineClockSyncNanos) / 1_000_000L);
        return Math.max(0L, base - elapsedMs);
    }

    public boolean hasIncomingDrawOffer() {
        return onlineActive && !onlineFinished && incomingDrawOfferFrom != null && !incomingDrawOfferFrom.isEmpty();
    }

    public String getIncomingDrawOfferFrom() {
        return incomingDrawOfferFrom;
    }

    public boolean isDrawOfferSent() {
        return drawOfferSent;
    }

    public void resyncOnlineFen(String fen) {
        if (!onlineActive || fen == null || fen.isEmpty()) {
            return;
        }
        this.onlineBoard.loadFromFen(fen);
        this.onlineLegalMoves = List.copyOf(this.onlineBoard.legalMoves());
        this.awaitingServerMove = false;
        this.pendingOnlineMove = null;
        this.suppressNextOnlineAnimation = false;
        this.premoveQueue.clear();
        this.activeAnimation = null;
        this.stateVersion++;
    }

    public void clearOnlineMatch() {
        this.onlineLowTimePlayed = false;
        this.onlineActive = false;
        this.onlineFinished = false;
        this.onlineBoard = new Board();
        this.onlineLastMove = null;
        this.onlineLegalMoves = List.of();
        this.onlineMoveHistory.clear();
        this.onlineSanHistory.clear();
        this.onlineOpponentName = "";
        this.onlineSpectating = false;
        this.onlineWhiteName = "";
        this.onlineWhiteUuid = null;
        this.onlineBlackName = "";
        this.onlineBlackUuid = null;
        this.onlineEndStatus = "";
        this.onlineWinnerSide = "";
        this.awaitingServerMove = false;
        this.pendingOnlineMove = null;
        this.suppressNextOnlineAnimation = false;
        this.onlineNotice = null;
        this.onlineTimed = false;
        this.onlinePgnTimeControl = "-";
        this.onlineWhiteTimeMs = 0L;
        this.onlineBlackTimeMs = 0L;
        this.onlineClockSyncNanos = 0L;
        this.incomingDrawOfferFrom = "";
        this.drawOfferSent = false;
        this.activeAnimation = null;
        this.premoveQueue.clear();
        if (this.mode == GameMode.ONLINE) {
            this.mode = GameMode.VS_BOT;
        }
        this.stateVersion++;
    }

    public boolean makeHumanMove(Move move, boolean animate) {
        if (!isHumanTurn() || isGameOver()) {
            return false;
        }

        if (mode == GameMode.ONLINE) {
            if (!ClientPlayNetworking.canSend(ChessMoveC2SPayload.TYPE)) {
                this.onlineNotice = Component.translatable("gui.twodchessmod.online_not_supported");
                this.stateVersion++;
                return false;
            }
            this.awaitingServerMove = true;
            this.pendingOnlineMove = move;
            this.suppressNextOnlineAnimation = !animate;
            this.onlineNotice = null;
            this.stateVersion++;
            ClientPlayNetworking.send(new ChessMoveC2SPayload(move.toString().toLowerCase(Locale.ROOT)));
            return true;
        }

        if (applyLocalMove(move, animate)) {
            tickLocalClock();
            if (isLocalGameOver()) {
                return false;
            }
            maybeTriggerBotMove();
            return true;
        }
        return false;
    }

    private boolean applyLocalMove(Move move, boolean animate) {
        tickLocalClock();
        if (isLocalGameOver()) {
            return false;
        }

        for (Move legal : localLegalMoves) {
            if (legal.getFrom() == move.getFrom()
                    && legal.getTo() == move.getTo()
                    && legal.getPromotion() == move.getPromotion()) {
                boolean isCapture = isCaptureMove(localBoard, legal.getFrom(), legal.getTo());
                Side movedSide = localBoard.getSideToMove();
                String sanBase = formatSanBase(localBoard, legal, isCapture);
                boolean isCastle = isCastlingMove(localBoard, legal.getFrom(), legal.getTo());

                if (localBoard.doMove(legal)) {
                    this.localLastMove = legal;
                    this.localLegalMoves = List.copyOf(this.localBoard.legalMoves());

                    boolean isCheck = this.localBoard.isKingAttacked();
                    boolean isMate = this.localBoard.isMated();

                    this.localMoveHistory.add(formatMoveNotation(
                            legal.getFrom(),
                            legal.getTo(),
                            legal.getPromotion().getPieceType(),
                            isCheck,
                            isMate
                    ));
                    this.localPlayedMoves.add(legal);
                    this.localSanHistory.add(sanBase + (isMate ? "#" : (isCheck ? "+" : "")));

                    if (this.localTimed && !isLocalGameOver()) {
                        if (movedSide == Side.WHITE) {
                            this.localWhiteTimeMs += this.localIncrementMs;
                        } else {
                            this.localBlackTimeMs += this.localIncrementMs;
                        }
                        this.localClockLastTickNanos = System.nanoTime();
                    }

                    Piece movedPiece = this.localBoard.getPiece(legal.getTo());
                    if (animate && movedPiece != Piece.NONE && ChessConfig.get().getAnimationStyle() != ChessConfig.AnimationStyle.NONE) {
                        this.activeAnimation = new MoveAnimation(legal.getFrom(), legal.getTo(), movedPiece, System.nanoTime());
                    } else {
                        this.activeAnimation = null;
                    }

                    playLocalEndOrMoveSound(this.localBoard, isCapture, isCastle);
                    if (isLocalGameOver()) {
                        this.premoveQueue.clear();
                    }
                    this.stateVersion++;
                    return true;
                }
                return false;
            }
        }
        return false;
    }

    // --- Премувы ---

    public boolean canUsePremoves() {
        if (isGameOver()) {
            return false;
        }
        if (mode == GameMode.VS_BOT) {
            return localBoard.getSideToMove() != humanSide;
        }
        if (mode == GameMode.ONLINE) {
            return onlineActive && !onlineFinished && !onlineSpectating
                    && (awaitingServerMove || onlineBoard.getSideToMove() != onlineMySide);
        }
        return false;
    }

    public Side getControlledSide() {
        return mode == GameMode.ONLINE ? onlineMySide : humanSide;
    }

    public Piece[][] getPreviewPieces() {
        Board board = getBoard();
        Piece[][] grid = new Piece[8][8];
        for (int file = 0; file < 8; file++) {
            for (int rank = 0; rank < 8; rank++) {
                grid[file][rank] = board.getPiece(SQUARES[file][rank]);
            }
        }

        if (mode == GameMode.ONLINE && awaitingServerMove && pendingOnlineMove != null) {
            applyVirtualMoveToGrid(
                    grid,
                    pendingOnlineMove.getFrom(),
                    pendingOnlineMove.getTo(),
                    pendingOnlineMove.getPromotion().getPieceType()
            );
        }

        for (Premove premove : premoveQueue) {
            applyVirtualMoveToGrid(grid, premove.from(), premove.to(), premove.promotion());
        }
        return grid;
    }

    private static void applyVirtualMoveToGrid(Piece[][] grid, Square from, Square to, PieceType promotion) {
        int fromFile = from.getFile().ordinal();
        int fromRank = from.getRank().ordinal();
        int toFile = to.getFile().ordinal();
        int toRank = to.getRank().ordinal();

        Piece moving = grid[fromFile][fromRank];
        if (moving == Piece.NONE) {
            return;
        }

        grid[fromFile][fromRank] = Piece.NONE;

        if (moving.getPieceType() == PieceType.PAWN && (toRank == 7 || toRank == 0)) {
            PieceType promoType = (promotion == null || promotion == PieceType.NONE)
                    ? PieceType.QUEEN
                    : promotion;
            moving = getPromotionPiece(moving.getPieceSide(), promoType);
        }

        if (moving.getPieceType() == PieceType.KING && Math.abs(toFile - fromFile) == 2 && fromRank == toRank) {
            if (toFile == 6 && grid[7][fromRank].getPieceType() == PieceType.ROOK) {
                grid[5][fromRank] = grid[7][fromRank];
                grid[7][fromRank] = Piece.NONE;
            } else if (toFile == 2 && grid[0][fromRank].getPieceType() == PieceType.ROOK) {
                grid[3][fromRank] = grid[0][fromRank];
                grid[0][fromRank] = Piece.NONE;
            }
        }

        grid[toFile][toRank] = moving;
    }

    public List<Square> getPremoveTargetsFrom(Square from) {
        if (!canUsePremoves()) {
            return List.of();
        }
        Piece[][] preview = getPreviewPieces();
        int f = from.getFile().ordinal();
        int r = from.getRank().ordinal();
        Piece piece = preview[f][r];
        if (piece == Piece.NONE || piece.getPieceSide() != getControlledSide()) {
            return List.of();
        }

        List<Square> targets = new ArrayList<>();
        for (int tf = 0; tf < 8; tf++) {
            for (int tr = 0; tr < 8; tr++) {
                if (tf == f && tr == r) {
                    continue;
                }
                if (isValidPremoveGeometry(piece, f, r, tf, tr)) {
                    targets.add(SQUARES[tf][tr]);
                }
            }
        }
        return targets;
    }

    public boolean isPremovePromotionMove(Square from, Square to) {
        Piece[][] preview = getPreviewPieces();
        Piece piece = preview[from.getFile().ordinal()][from.getRank().ordinal()];
        if (piece == Piece.NONE || piece.getPieceType() != PieceType.PAWN) {
            return false;
        }
        int toRank = to.getRank().ordinal();
        return (piece.getPieceSide() == Side.WHITE && toRank == 7)
                || (piece.getPieceSide() == Side.BLACK && toRank == 0);
    }

    public boolean queuePremove(Square from, Square to, PieceType promotion) {
        if (!canUsePremoves()) {
            return false;
        }
        List<Square> validTargets = getPremoveTargetsFrom(from);
        if (!validTargets.contains(to)) {
            return false;
        }
        PieceType promo = (promotion == null) ? PieceType.NONE : promotion;
        this.premoveQueue.add(new Premove(from, to, promo));
        this.stateVersion++;
        return true;
    }

    public void clearPremoves() {
        if (!this.premoveQueue.isEmpty()) {
            this.premoveQueue.clear();
            this.stateVersion++;
        }
    }

    public boolean hasPremoves() {
        return !this.premoveQueue.isEmpty();
    }

    public List<Premove> getPremoveQueue() {
        return premoveQueue;
    }

    private void tryExecuteNextPremove() {
        if (premoveQueue.isEmpty() || !isHumanTurn() || isGameOver()) {
            return;
        }

        Premove next = premoveQueue.remove(0);
        PieceType desiredPromo = (next.promotion() == null || next.promotion() == PieceType.NONE)
                ? PieceType.QUEEN
                : next.promotion();

        Move matched = null;
        for (Move legal : getLegalMoves()) {
            if (legal.getFrom() == next.from() && legal.getTo() == next.to()) {
                if (legal.getPromotion() == Piece.NONE || legal.getPromotion().getPieceType() == desiredPromo) {
                    matched = legal;
                    break;
                }
            }
        }

        if (matched != null) {
            makeHumanMove(matched, false);
        } else {
            premoveQueue.clear();
            this.stateVersion++;
        }
    }

    private static boolean isValidPremoveGeometry(Piece piece, int f, int r, int tf, int tr) {
        int df = Math.abs(tf - f);
        int dr = Math.abs(tr - r);
        return switch (piece.getPieceType()) {
            case PAWN -> {
                int dir = piece.getPieceSide() == Side.WHITE ? 1 : -1;
                int startRank = piece.getPieceSide() == Side.WHITE ? 1 : 6;
                int signedDr = tr - r;
                if (df == 0 && signedDr == dir) {
                    yield true;
                }
                if (df == 0 && r == startRank && signedDr == 2 * dir) {
                    yield true;
                }
                yield df == 1 && signedDr == dir;
            }
            case KNIGHT -> (df == 1 && dr == 2) || (df == 2 && dr == 1);
            case BISHOP -> df == dr && df > 0;
            case ROOK -> (df == 0 || dr == 0) && (df + dr > 0);
            case QUEEN -> (df == dr && df > 0) || ((df == 0 || dr == 0) && (df + dr > 0));
            case KING -> {
                if (df <= 1 && dr <= 1 && (df + dr > 0)) {
                    yield true;
                }
                int homeRank = piece.getPieceSide() == Side.WHITE ? 0 : 7;
                yield f == 4 && r == homeRank && tr == homeRank && df == 2;
            }
            default -> false;
        };
    }

    private static Piece getPromotionPiece(Side side, PieceType type) {
        if (side == Side.WHITE) {
            return switch (type) {
                case QUEEN -> Piece.WHITE_QUEEN;
                case ROOK -> Piece.WHITE_ROOK;
                case BISHOP -> Piece.WHITE_BISHOP;
                case KNIGHT -> Piece.WHITE_KNIGHT;
                default -> Piece.WHITE_QUEEN;
            };
        }
        return switch (type) {
            case QUEEN -> Piece.BLACK_QUEEN;
            case ROOK -> Piece.BLACK_ROOK;
            case BISHOP -> Piece.BLACK_BISHOP;
            case KNIGHT -> Piece.BLACK_KNIGHT;
            default -> Piece.BLACK_QUEEN;
        };
    }

    private static boolean isCaptureMove(Board board, Square from, Square to) {
        if (board.getPiece(to) != Piece.NONE) {
            return true;
        }
        Piece moving = board.getPiece(from);
        return moving.getPieceType() == PieceType.PAWN && from.getFile() != to.getFile();
    }

    private static boolean isCastlingMove(Board boardBefore, Square from, Square to) {
        Piece moving = boardBefore.getPiece(from);
        return moving.getPieceType() == PieceType.KING
                && Math.abs(from.getFile().ordinal() - to.getFile().ordinal()) == 2;
    }

    private void playLocalEndOrMoveSound(Board boardAfterMove, boolean isCapture, boolean isCastle) {
        if (boardAfterMove.isMated()) {
            Side winner = boardAfterMove.getSideToMove().flip();
            if (mode == GameMode.VS_BOT && winner != humanSide) {
                ChessSounds.playDefeat();
            } else {
                ChessSounds.playVictory();
            }
        } else if (boardAfterMove.isStaleMate() || boardAfterMove.isDraw()) {
            ChessSounds.playDraw();
        } else {
            playOngoingMoveSound(boardAfterMove, isCapture, isCastle);
        }
    }

    private static void playOngoingMoveSound(Board boardAfterMove, boolean isCapture, boolean isCastle) {
        if (boardAfterMove.isKingAttacked()) {
            ChessSounds.playCheck();
        } else if (isCapture) {
            ChessSounds.playCapture();
        } else if (isCastle) {
            ChessSounds.playCastle();
        } else {
            ChessSounds.playMove();
        }
    }

    private static String formatMoveNotation(
            Square from,
            Square to,
            PieceType promotionType,
            boolean check,
            boolean mate
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(from.toString().toLowerCase(Locale.ROOT));
        sb.append('-');
        sb.append(to.toString().toLowerCase(Locale.ROOT));
        if (promotionType != null && promotionType != PieceType.NONE) {
            switch (promotionType) {
                case QUEEN -> sb.append("=Q");
                case ROOK -> sb.append("=R");
                case BISHOP -> sb.append("=B");
                case KNIGHT -> sb.append("=N");
                default -> {
                }
            }
        }
        if (mate) {
            sb.append('#');
        } else if (check) {
            sb.append('+');
        }
        return sb.toString();
    }

    private static String formatSan(Board boardBefore, Move move, boolean isCapture, boolean check, boolean mate) {
        return formatSanBase(boardBefore, move, isCapture) + (mate ? "#" : (check ? "+" : ""));
    }

    private static String formatSanBase(Board boardBefore, Move move, boolean isCapture) {
        Piece moving = boardBefore.getPiece(move.getFrom());
        if (moving == Piece.NONE) {
            return move.toString().toLowerCase(Locale.ROOT);
        }
        PieceType type = moving.getPieceType();
        if (type == PieceType.KING && Math.abs(move.getTo().getFile().ordinal() - move.getFrom().getFile().ordinal()) == 2) {
            return move.getTo().getFile().ordinal() == 6 ? "O-O" : "O-O-O";
        }

        StringBuilder sb = new StringBuilder();
        String fromStr = move.getFrom().toString().toLowerCase(Locale.ROOT);
        String toStr = move.getTo().toString().toLowerCase(Locale.ROOT);

        if (type == PieceType.PAWN) {
            if (isCapture) {
                sb.append(fromStr.charAt(0)).append('x');
            }
            sb.append(toStr);
            if (move.getPromotion() != Piece.NONE) {
                sb.append('=').append(pieceLetter(move.getPromotion().getPieceType()));
            }
            return sb.toString();
        }

        sb.append(pieceLetter(type));
        boolean sameTargetExists = false;
        boolean sameFile = false;
        boolean sameRank = false;
        for (Move other : boardBefore.legalMoves()) {
            if (other.getFrom() != move.getFrom() && other.getTo() == move.getTo()) {
                Piece otherPiece = boardBefore.getPiece(other.getFrom());
                if (otherPiece.getPieceType() == type && otherPiece.getPieceSide() == moving.getPieceSide()) {
                    sameTargetExists = true;
                    if (other.getFrom().getFile() == move.getFrom().getFile()) {
                        sameFile = true;
                    }
                    if (other.getFrom().getRank() == move.getFrom().getRank()) {
                        sameRank = true;
                    }
                }
            }
        }
        if (sameTargetExists) {
            if (!sameFile) {
                sb.append(fromStr.charAt(0));
            } else if (!sameRank) {
                sb.append(fromStr.charAt(1));
            } else {
                sb.append(fromStr);
            }
        }
        if (isCapture) {
            sb.append('x');
        }
        sb.append(toStr);
        return sb.toString();
    }

    private static char pieceLetter(PieceType type) {
        return switch (type) {
            case KNIGHT -> 'N';
            case BISHOP -> 'B';
            case ROOK -> 'R';
            case QUEEN -> 'Q';
            case KING -> 'K';
            default -> 'P';
        };
    }

    private void maybeTriggerBotMove() {
        if (mode != GameMode.VS_BOT || botThinking || isLocalGameOver()) {
            return;
        }
        if (localBoard.getSideToMove() == humanSide) {
            return;
        }

        final int expectedGameId = this.botGameId;
        final String fenSnapshot = this.localBoard.getFen();
        final BotDifficulty selectedDifficulty = this.difficulty;

        long configuredLimit = ChessConfig.get().getBotTimeLimitMs();
        if (localTimed) {
            Side botSide = humanSide.flip();
            long botRemaining = botSide == Side.WHITE ? localWhiteTimeMs : localBlackTimeMs;
            configuredLimit = Math.max(150L, Math.min(configuredLimit, botRemaining - 150L));
        }
        final long effectiveBotLimitMs = configuredLimit;
        final boolean timedMatch = localTimed;

        this.botThinking = true;
        this.stateVersion++;

        CompletableFuture
                .supplyAsync(() -> {
                    long minDelayMs = switch (selectedDifficulty) {
                        case WOOD, NOVICE, APPRENTICE -> ThreadLocalRandom.current().nextLong(300L, 500L);
                        case AMATEUR, CLUB -> ThreadLocalRandom.current().nextLong(350L, 600L);
                        case CANDIDATE, MASTER, GRANDMASTER -> 400L;
                    };
                    if (timedMatch) {
                        minDelayMs = Math.min(minDelayMs, Math.max(50L, effectiveBotLimitMs / 2L));
                    }
                    long startMs = System.currentTimeMillis();
                    Move bestMove = ChessBot.findBestMove(fenSnapshot, selectedDifficulty, effectiveBotLimitMs);
                    long remainingMs = minDelayMs - (System.currentTimeMillis() - startMs);
                    if (remainingMs > 0L) {
                        try {
                            Thread.sleep(remainingMs);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    }
                    return bestMove;
                })
                .whenComplete((move, throwable) -> Minecraft.getInstance().execute(() -> {
                    if (expectedGameId != this.botGameId) {
                        return;
                    }
                    this.botThinking = false;

                    if (throwable != null) {
                        TwoDChessMod.LOGGER.error("Chess bot search failed", throwable);
                        this.stateVersion++;
                        return;
                    }

                    if (move != null && mode == GameMode.VS_BOT && !isLocalGameOver() && localBoard.getSideToMove() != humanSide) {
                        applyLocalMove(move, true);
                        if (mode == GameMode.VS_BOT && !isLocalGameOver() && localBoard.getSideToMove() == humanSide) {
                            tryExecuteNextPremove();
                        }
                    } else {
                        this.stateVersion++;
                    }
                }));
    }

    public boolean isHumanTurn() {
        if (mode == GameMode.ONLINE) {
            return onlineActive && !onlineFinished && !onlineSpectating && !awaitingServerMove
                    && onlineBoard.getSideToMove() == onlineMySide;
        }
        if (mode == GameMode.LOCAL) {
            return !isLocalGameOver();
        }
        return !botThinking && !isLocalGameOver() && localBoard.getSideToMove() == humanSide;
    }

    public boolean shouldFlipBoard() {
        boolean baseFlip = (mode == GameMode.ONLINE && onlineActive && onlineMySide == Side.BLACK)
                || (mode == GameMode.VS_BOT && humanSide == Side.BLACK);
        return baseFlip ^ manualFlipped;
    }

    public MoveAnimation getActiveAnimation() {
        if (activeAnimation == null) {
            return null;
        }
        long durationNanos = ChessConfig.get().getAnimationStyle().getDurationNanos();
        if (durationNanos <= 0L || System.nanoTime() - activeAnimation.startNanos() >= durationNanos) {
            activeAnimation = null;
            return null;
        }
        return activeAnimation;
    }

    public Board getBoard() {
        return mode == GameMode.ONLINE ? onlineBoard : localBoard;
    }

    public Move getLastMove() {
        return mode == GameMode.ONLINE ? onlineLastMove : localLastMove;
    }

    public List<Move> getLegalMoves() {
        return mode == GameMode.ONLINE ? onlineLegalMoves : localLegalMoves;
    }

    public List<String> getMoveHistory() {
        return mode == GameMode.ONLINE ? onlineMoveHistory : localMoveHistory;
    }

    public boolean isGameOver() {
        if (mode == GameMode.ONLINE) {
            return !onlineActive || onlineFinished;
        }
        return isLocalGameOver();
    }

    public boolean isGameInProgress() {
        if (mode == GameMode.ONLINE) {
            return onlineActive && !onlineFinished && !onlineSpectating;
        }
        return !isLocalGameOver() && (!localMoveHistory.isEmpty() || botThinking);
    }

    public void surrenderCurrentGame() {
        if (!isGameInProgress()) {
            return;
        }
        if (mode == GameMode.ONLINE) {
            sendResign();
            return;
        }
        this.botGameId++;
        this.botThinking = false;
        this.premoveQueue.clear();
        this.activeAnimation = null;
        this.localResigned = true;
        this.localTimedOut = false;
        initLocalClocks();
        this.localResignedSide = (mode == GameMode.VS_BOT) ? humanSide : localBoard.getSideToMove();
        if (mode == GameMode.VS_BOT) {
            ChessSounds.playDefeat();
        } else {
            ChessSounds.playVictory();
        }
        this.stateVersion++;
    }

    public boolean isLocalResigned() {
        return localResigned;
    }

    public Side getLocalResignedSide() {
        return localResignedSide;
    }

    private boolean isLocalGameOver() {
        return localResigned || localTimedOut || localBoard.isMated() || localBoard.isStaleMate() || localBoard.isDraw();
    }

    public GameMode getMode() {
        return mode;
    }

    public BotDifficulty getDifficulty() {
        return difficulty;
    }

    public Side getHumanSide() {
        return humanSide;
    }

    public boolean isBotThinking() {
        return mode == GameMode.VS_BOT && botThinking;
    }

    public boolean isOnlineMatchActive() {
        return onlineActive;
    }

    public boolean isOnlineMatchFinished() {
        return onlineFinished;
    }

    public String getOnlineOpponentName() {
        return onlineOpponentName;
    }

    public Side getOnlineMySide() {
        return onlineMySide;
    }

    public String getOnlineEndStatus() {
        return onlineEndStatus;
    }

    public String getOnlineWinnerSide() {
        return onlineWinnerSide;
    }

    public Component getOnlineNotice() {
        return onlineNotice;
    }

    public void setOnlineNotice(Component notice) {
        this.onlineNotice = notice;
        this.stateVersion++;
    }

    public long getStateVersion() {
        return stateVersion;
    }
}