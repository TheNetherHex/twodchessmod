package io.github.hex00.twodchessmod.server;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.move.Move;
import io.github.hex00.twodchessmod.chess.MatchStatus;
import io.github.hex00.twodchessmod.chess.TimeControl;
import io.github.hex00.twodchessmod.network.ChessDrawOfferS2CPayload;
import io.github.hex00.twodchessmod.network.ChessErrorS2CPayload;
import io.github.hex00.twodchessmod.network.ChessMatchStartS2CPayload;
import io.github.hex00.twodchessmod.network.ChessMatchUpdateS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import io.github.hex00.twodchessmod.chess.ChessNotationHelper;
import io.github.hex00.twodchessmod.network.ChessSpectateStartS2CPayload;
import io.github.hex00.twodchessmod.network.PlayerListSyncS2CPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import io.github.hex00.twodchessmod.network.ChessIgnoreSyncS2CPayload;
import io.github.hex00.twodchessmod.network.VoteCloseS2CPayload;
import io.github.hex00.twodchessmod.network.VoteStateS2CPayload;
import io.github.hex00.twodchessmod.network.ChessInviteReceivedS2CPayload;
import io.github.hex00.twodchessmod.network.ChessInviteRemovedS2CPayload;
import java.util.Iterator;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ChessServerManager {
    private static final long INVITE_TTL_MILLIS = 60_000L;
    private static final long INVITE_TARGET_COOLDOWN_MS = 25_000L;
    private static final long INVITE_GLOBAL_COOLDOWN_MS = 5_000L;
    private static int cleanupCounter = 0;
    private static final Map<UUID, Long> LAST_LIST_REQUEST = new HashMap<>();

    private static final class PrivacyData {
        boolean whitelistMode = false;
        final Set<String> ignoredLower = new HashSet<>();
        final Set<String> whitelistLower = new HashSet<>();
    }

    private record InviteKey(UUID inviterId, UUID targetId) {
    }

    private record PendingInvite(
            UUID inviterId,
            String inviterName,
            UUID targetId,
            TimeControl timeControl,
            long expiresAtMillis
    ) {
    }

    private static final class ActiveMatch {
        final UUID whitePlayer;
        final UUID blackPlayer;
        final Board board = new Board();
        final TimeControl timeControl;
        long whiteTimeMs;
        long blackTimeMs;
        final long incrementMs;
        long lastMoveTimestampMs;
        UUID drawOfferFrom = null;
        boolean finished = false;
        final List<String> moveHistory = new ArrayList<>();
        final List<String> sanHistory = new ArrayList<>();
        final Set<UUID> spectators = new HashSet<>();
        String lastFrom = "";
        String lastTo = "";

        ActiveMatch(UUID whitePlayer, UUID blackPlayer, TimeControl timeControl, long startTimestampMs) {
            this.whitePlayer = whitePlayer;
            this.blackPlayer = blackPlayer;
            this.timeControl = timeControl;
            if (timeControl.isTimed()) {
                this.whiteTimeMs = timeControl.getInitialTimeMs();
                this.blackTimeMs = timeControl.getInitialTimeMs();
                this.incrementMs = timeControl.getIncrementMs();
                this.lastMoveTimestampMs = startTimestampMs;
            } else {
                this.whiteTimeMs = 0L;
                this.blackTimeMs = 0L;
                this.incrementMs = 0L;
                this.lastMoveTimestampMs = 0L;
            }
        }
    }

    private static final Map<UUID, ActiveMatch> ACTIVE_MATCHES = new HashMap<>();
    private static final Map<UUID, VotingSession> VOTING_SESSIONS = new HashMap<>();
    private static final Map<InviteKey, PendingInvite> PENDING_INVITES = new HashMap<>();

    private static boolean isPlayerBusy(UUID playerId) {
        return ACTIVE_MATCHES.containsKey(playerId) || VOTING_SESSIONS.containsKey(playerId);
    }
    private static final Map<UUID, ActiveMatch> SPECTATING_MATCHES = new HashMap<>();
    private static final UUID EMPTY_UUID = new UUID(0L, 0L);
    private static int pendingSyncTicks = -1;
    private static final Map<UUID, Long> LAST_INVITE_GLOBAL = new HashMap<>();
    private static final Map<InviteKey, Long> LAST_INVITE_TO_TARGET = new HashMap<>();
    private static final Map<UUID, PrivacyData> PRIVACY_SETTINGS = new HashMap<>();

    private ChessServerManager() {
    }

    public static void clearAll() {
        VOTING_SESSIONS.clear();
        LAST_INVITE_GLOBAL.clear();
        LAST_INVITE_TO_TARGET.clear();
        PRIVACY_SETTINGS.clear();
        SPECTATING_MATCHES.clear(); pendingSyncTicks = -1;
        ACTIVE_MATCHES.clear();
        PENDING_INVITES.clear();
        LAST_LIST_REQUEST.clear(); cleanupCounter = 0;
    }

    private static void cleanupExpiredInvites() {
        long now = System.currentTimeMillis();
        PENDING_INVITES.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis() < now);
    }

    public static void tick(MinecraftServer server) {
        if (++cleanupCounter >= 20) {
            cleanupCounter = 0;
            cleanupExpiredInvites();
        }
        if (pendingSyncTicks > 0) {
            pendingSyncTicks--;
        } else if (pendingSyncTicks == 0) {
            pendingSyncTicks = -1;
            broadcastPlayerList(server, null);
        }
        if (!VOTING_SESSIONS.isEmpty()) {
            long now = System.currentTimeMillis();
            Set<VotingSession> uniqueVotes = new HashSet<>(VOTING_SESSIONS.values());
            for (VotingSession session : uniqueVotes) {
                if (session.isExpired(now)) {
                    resolveVotingSession(server, session);
                }
            }
        }
        if (ACTIVE_MATCHES.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        Set<ActiveMatch> uniqueMatches = new HashSet<>(ACTIVE_MATCHES.values());
        for (ActiveMatch match : uniqueMatches) {
            if (match.finished || !match.timeControl.isTimed()) {
                continue;
            }
            long elapsed = Math.max(0L, now - match.lastMoveTimestampMs);
            Side activeSide = match.board.getSideToMove();
            long remaining = (activeSide == Side.WHITE ? match.whiteTimeMs : match.blackTimeMs) - elapsed;
            if (remaining <= 0L) {
                handleTimeout(server, match, activeSide, now);
            }
        }
    }

    public static void schedulePlayerListSync() {
        pendingSyncTicks = 3;
    }

    public static void updatePrivacySettings(
            ServerPlayer player,
            boolean whitelistMode,
            List<String> ignoredPlayers,
            List<String> whitelistPlayers
    ) {
        if (player == null) {
            return;
        }
        PrivacyData data = PRIVACY_SETTINGS.computeIfAbsent(player.getUUID(), id -> new PrivacyData());
        data.whitelistMode = whitelistMode;
        data.ignoredLower.clear();
        if (ignoredPlayers != null) {
            for (String s : ignoredPlayers) {
                if (s != null && !s.isBlank()) {
                    data.ignoredLower.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        data.whitelistLower.clear();
        if (whitelistPlayers != null) {
            for (String s : whitelistPlayers) {
                if (s != null && !s.isBlank()) {
                    data.whitelistLower.add(s.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    public static int toggleIgnore(
            MinecraftServer server,
            ServerPlayer player,
            String targetName,
            CommandSourceStack source
    ) {
        String trimmed = targetName == null ? "" : targetName.trim();
        if (trimmed.isEmpty()) {
            reportFailure(player, source, "message.twodchessmod.enter_nickname", "Enter player nickname.", "");
            return 0;
        }
        if (trimmed.equalsIgnoreCase(player.getScoreboardName())) {
            reportFailure(player, source, "message.twodchessmod.cannot_ignore_self", "You cannot ignore yourself.", "");
            return 0;
        }

        String lower = trimmed.toLowerCase(Locale.ROOT);
        PrivacyData data = PRIVACY_SETTINGS.computeIfAbsent(player.getUUID(), id -> new PrivacyData());
        boolean nowIgnored;
        if (data.ignoredLower.contains(lower)) {
            data.ignoredLower.remove(lower);
            nowIgnored = false;
        } else {
            data.ignoredLower.add(lower);
            nowIgnored = true;
        }

        sendSafe(player, new ChessIgnoreSyncS2CPayload(lower, nowIgnored));

        Component msg = Component.translatableWithFallback(
                nowIgnored ? "message.twodchessmod.player_ignored" : "message.twodchessmod.player_unignored",
                nowIgnored ? "%s added to your ignore list." : "%s removed from your ignore list.",
                trimmed
        );
        if (source != null) {
            source.sendSuccess(() -> msg, false);
        } else {
            player.sendSystemMessage(msg);
        }
        return 1;
    }

    public static void sendPlayerList(MinecraftServer server, ServerPlayer target) {
        long now = System.currentTimeMillis();
        Long last = LAST_LIST_REQUEST.get(target.getUUID());
        if (last != null && now - last < 1_000L) {
            return;
        }
        LAST_LIST_REQUEST.put(target.getUUID(), now);
        if (target == null || !ServerPlayNetworking.canSend(target, PlayerListSyncS2CPayload.TYPE)) {
            return;
        }
        sendSafe(target, buildPlayerListPayload(server, null));
    }

    public static void broadcastPlayerList(MinecraftServer server, UUID excludeUuid) {
        PlayerListSyncS2CPayload payload = buildPlayerListPayload(server, excludeUuid);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (excludeUuid != null && player.getUUID().equals(excludeUuid)) {
                continue;
            }
            sendSafe(player, payload);
        }
    }

    private static PlayerListSyncS2CPayload buildPlayerListPayload(MinecraftServer server, UUID excludeUuid) {
        List<PlayerListSyncS2CPayload.PlayerEntry> entries = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (excludeUuid != null && id.equals(excludeUuid)) {
                continue;
            }
            boolean hasMod = ServerPlayNetworking.canSend(p, PlayerListSyncS2CPayload.TYPE);
            ActiveMatch match = ACTIVE_MATCHES.get(id);
            PlayerListSyncS2CPayload.ChessStatus status = PlayerListSyncS2CPayload.ChessStatus.LOBBY;
            String oppName = "";
            UUID oppUuid = EMPTY_UUID;
            if (match != null && !match.finished) {
                status = PlayerListSyncS2CPayload.ChessStatus.IN_GAME;
                oppUuid = id.equals(match.whitePlayer) ? match.blackPlayer : match.whitePlayer;
                ServerPlayer opp = server.getPlayerList().getPlayer(oppUuid);
                oppName = opp != null ? opp.getScoreboardName() : "";
            } else {
                VotingSession voting = VOTING_SESSIONS.get(id);
                if (voting != null) {
                    status = PlayerListSyncS2CPayload.ChessStatus.IN_GAME;
                    oppUuid = voting.getOpponent(id);
                    ServerPlayer opp = server.getPlayerList().getPlayer(oppUuid);
                    oppName = opp != null ? opp.getScoreboardName() : "";
                }
            }
            entries.add(new PlayerListSyncS2CPayload.PlayerEntry(id, p.getScoreboardName(), hasMod, status, oppName, oppUuid));
        }
        entries.sort(Comparator
                .comparing((PlayerListSyncS2CPayload.PlayerEntry e) -> !e.hasMod())
                .thenComparing(e -> e.status() != PlayerListSyncS2CPayload.ChessStatus.IN_GAME)
                .thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
        return new PlayerListSyncS2CPayload(entries);
    }

    private static void sendToMatchAndSpectators(MinecraftServer server, ActiveMatch match, CustomPacketPayload payload) {
        sendSafe(server.getPlayerList().getPlayer(match.whitePlayer), payload);
        sendSafe(server.getPlayerList().getPlayer(match.blackPlayer), payload);
        for (UUID specId : match.spectators) {
            sendSafe(server.getPlayerList().getPlayer(specId), payload);
        }
    }

    private static void handleTimeout(MinecraftServer server, ActiveMatch match, Side flaggedSide, long now) {
        if (flaggedSide == Side.WHITE) {
            match.whiteTimeMs = 0L;
        } else {
            match.blackTimeMs = 0L;
        }
        match.lastMoveTimestampMs = now;
        match.drawOfferFrom = null;
        String winnerSide = flaggedSide.flip().name();

        finishMatch(match);
        broadcastPlayerList(server, null);

        ServerPlayer white = server.getPlayerList().getPlayer(match.whitePlayer);
        ServerPlayer black = server.getPlayerList().getPlayer(match.blackPlayer);

        ChessMatchUpdateS2CPayload update = new ChessMatchUpdateS2CPayload(
                match.board.getFen(),
                "",
                "",
                MatchStatus.TIMEOUT.name(),
                winnerSide,
                match.whiteTimeMs,
                match.blackTimeMs,
                match.incrementMs,
                match.lastMoveTimestampMs
        );
        sendToMatchAndSpectators(server, match, update);

        Component msg = Component.translatableWithFallback(
                "WHITE".equals(winnerSide)
                        ? "status.twodchessmod.timeout_white"
                        : "status.twodchessmod.timeout_black",
                "WHITE".equals(winnerSide) ? "Time out — White wins!" : "Time out — Black wins!"
        );
        if (white != null) {
            white.sendSystemMessage(msg);
        }
        if (black != null) {
            black.sendSystemMessage(msg);
        }
    }

    private static void freezeClocksAtEnd(ActiveMatch match, long now) {
        if (!match.timeControl.isTimed()) {
            return;
        }
        long elapsed = Math.max(0L, now - match.lastMoveTimestampMs);
        if (match.board.getSideToMove() == Side.WHITE) {
            match.whiteTimeMs = Math.max(0L, match.whiteTimeMs - elapsed);
        } else {
            match.blackTimeMs = Math.max(0L, match.blackTimeMs - elapsed);
        }
        match.lastMoveTimestampMs = now;
    }

    public static int inviteByName(
            MinecraftServer server,
            ServerPlayer inviter,
            String targetName,
            String timeControlId
    ) {
        String trimmed = targetName == null ? "" : targetName.trim();
        if (trimmed.isEmpty()) {
            sendError(inviter, "message.twodchessmod.enter_nickname", "Enter player nickname.", "", false, "");
            return 0;
        }
        ServerPlayer target = server.getPlayerList().getPlayerByName(trimmed);
        if (target == null) {
            sendError(inviter, "message.twodchessmod.player_not_found", "Player %s is not online.", trimmed, false, "");
            return 0;
        }
        return invite(server, inviter, target, TimeControl.fromId(timeControlId), null);
    }

    public static int invite(
            MinecraftServer server,
            ServerPlayer inviter,
            ServerPlayer target,
            TimeControl timeControl,
            CommandSourceStack source
    ) {
        cleanupExpiredInvites();

        if (inviter.getUUID().equals(target.getUUID())) {
            reportFailure(inviter, source, "message.twodchessmod.cannot_invite_self",
                    "You cannot challenge yourself.", "");
            return 0;
        }

        if (!hasMod(inviter)) {
            reportFailure(inviter, source, "message.twodchessmod.sender_no_mod",
                    "You need 2D Chess Mod installed to play online.", "");
            return 0;
        }

        if (!hasMod(target)) {
            reportFailure(inviter, source, "message.twodchessmod.player_no_mod",
                    "Player %s does not have 2D Chess Mod installed.", target.getScoreboardName());
            return 0;
        }

        if (isPlayerBusy(inviter.getUUID())) {
            reportFailure(inviter, source, "message.twodchessmod.already_in_match",
                    "You are already in an active chess match.", "");
            return 0;
        }

        if (isPlayerBusy(target.getUUID())) {
            reportFailure(inviter, source, "message.twodchessmod.target_in_match",
                    "Player %s is already in an active chess match.", target.getScoreboardName());
            return 0;
        }



        PrivacyData targetPrivacy = PRIVACY_SETTINGS.get(target.getUUID());
        if (targetPrivacy != null) {
            String inviterLower = inviter.getScoreboardName().toLowerCase(Locale.ROOT);
            boolean blocked = targetPrivacy.ignoredLower.contains(inviterLower)
                    || (targetPrivacy.whitelistMode && !targetPrivacy.whitelistLower.contains(inviterLower));
            if (blocked) {
                reportFailure(inviter, source, "message.twodchessmod.target_not_accepting_invites",
                        "Player is not accepting chess invitations.", "");
                return 0;
            }
        }

        long now = System.currentTimeMillis();
        InviteKey key = new InviteKey(inviter.getUUID(), target.getUUID());
        Long lastToTarget = LAST_INVITE_TO_TARGET.get(key);
        long targetRemainMs = (lastToTarget != null) ? (INVITE_TARGET_COOLDOWN_MS - (now - lastToTarget)) : 0L;
        Long lastGlobal = LAST_INVITE_GLOBAL.get(inviter.getUUID());
        long globalRemainMs = (lastGlobal != null) ? (INVITE_GLOBAL_COOLDOWN_MS - (now - lastGlobal)) : 0L;
        long remainMs = Math.max(targetRemainMs, globalRemainMs);
        if (remainMs > 0L) {
            long remainSec = Math.max(1L, (remainMs + 999L) / 1000L);
            reportFailure(inviter, source, "message.twodchessmod.invite_cooldown",
                    "Please wait %s s before sending another challenge.", String.valueOf(remainSec));
            return 0;
        }

        LAST_INVITE_GLOBAL.put(inviter.getUUID(), now);
        LAST_INVITE_TO_TARGET.put(key, now);

        TimeControl tc = timeControl != null ? timeControl : TimeControl.UNLIMITED;
        PENDING_INVITES.put(key, new PendingInvite(
                inviter.getUUID(),
                inviter.getScoreboardName(),
                target.getUUID(),
                tc,
                System.currentTimeMillis() + INVITE_TTL_MILLIS
        ));

        Component tcLabel = Component.translatableWithFallback(tc.getTranslationKey(), tc.getId());
        Component sentMsg = tc.isTimed()
                ? Component.translatableWithFallback(
                "message.twodchessmod.invite_sent_timed",
                "Chess challenge (%s) sent to %s.",
                tcLabel,
                target.getScoreboardName()
        )
                : Component.translatableWithFallback(
                "message.twodchessmod.invite_sent",
                "Chess challenge sent to %s.",
                target.getScoreboardName()
        );

        if (source != null) {
            source.sendSuccess(() -> sentMsg, false);
        } else {
            inviter.sendSystemMessage(sentMsg);
        }

        String inviterName = inviter.getScoreboardName();
        MutableComponent inviteMsg = (tc.isTimed()
                ? Component.translatableWithFallback(
                "message.twodchessmod.invite_received_timed",
                "%s challenged you to 2D Chess (%s)!",
                inviterName,
                tcLabel
        )
                : Component.translatableWithFallback(
                "message.twodchessmod.invite_received",
                "%s challenged you to 2D Chess!",
                inviterName
        )).copy();

        MutableComponent acceptBtn = Component.translatableWithFallback(
                "message.twodchessmod.invite_accept_btn",
                "[Accept]"
        ).setStyle(Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/chess accept " + inviterName))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatableWithFallback("message.twodchessmod.invite_accept_hover", "Accept challenge")))
        );

        MutableComponent declineBtn = Component.translatableWithFallback(
                "message.twodchessmod.invite_decline_btn",
                "[Decline]"
        ).setStyle(Style.EMPTY
                .withColor(ChatFormatting.RED)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/chess decline " + inviterName))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatableWithFallback("message.twodchessmod.invite_decline_hover", "Decline challenge")))
        );

        target.sendSystemMessage(inviteMsg.append(" ").append(acceptBtn).append(" ").append(declineBtn));
        sendSafe(target, new ChessInviteReceivedS2CPayload(
                inviter.getUUID(),
                inviter.getScoreboardName(),
                INVITE_TTL_MILLIS
        ));
        return 1;
    }

    public static int acceptByName(MinecraftServer server, ServerPlayer target, String inviterName) {
        ServerPlayer inviter = server.getPlayerList().getPlayerByName(inviterName);
        if (inviter == null) {
            sendError(target, "message.twodchessmod.player_not_found", "Player %s is not online.", inviterName, false, "");
            return 0;
        }
        return accept(server, target, inviter, null);
    }

    public static void handleVoteSelect(MinecraftServer server, ServerPlayer player, TimeControl time, Side side) {
        VotingSession session = VOTING_SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        VotingSession.PlayerVote vote = session.getVote(player.getUUID());
        if (vote == null || vote.ready) {
            return;
        }
        boolean changed = false;
        if (time != null && time.isTimed() && vote.time != time) {
            vote.time = time;
            changed = true;
        }
        if (side != null && vote.side != side) {
            vote.side = side;
            changed = true;
        }
        if (changed) {
            sendVoteState(server, session);
        }
    }

    public static void handleVoteReady(MinecraftServer server, ServerPlayer player) {
        VotingSession session = VOTING_SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        VotingSession.PlayerVote vote = session.getVote(player.getUUID());
        if (vote == null || vote.ready || vote.time == null || vote.side == null) {
            return;
        }
        vote.ready = true;
        if (session.areBothReady()) {
            resolveVotingSession(server, session);
        } else {
            sendVoteState(server, session);
        }
    }

    public static void handleVoteCancel(MinecraftServer server, ServerPlayer player) {
        VotingSession session = VOTING_SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        VOTING_SESSIONS.remove(session.playerA);
        VOTING_SESSIONS.remove(session.playerB);

        UUID oppId = session.getOpponent(player.getUUID());
        ServerPlayer opp = server.getPlayerList().getPlayer(oppId);
        sendSafe(player, new VoteCloseS2CPayload(
                "message.twodchessmod.vote_cancelled_self",
                "You left the match voting.",
                ""
        ));
        if (opp != null) {
            sendSafe(opp, new VoteCloseS2CPayload(
                    "message.twodchessmod.vote_cancelled_opponent",
                    "%s cancelled the match voting.",
                    player.getScoreboardName()
            ));
        }
        broadcastPlayerList(server, null);
    }

    private static void sendVoteState(MinecraftServer server, VotingSession session) {
        ServerPlayer pA = server.getPlayerList().getPlayer(session.playerA);
        ServerPlayer pB = server.getPlayerList().getPlayer(session.playerB);
        if (pA == null || pB == null) {
            return;
        }
        long remainingMs = session.getRemainingMs(System.currentTimeMillis());
        sendSafe(pA, new VoteStateS2CPayload(
                pB.getUUID(), pB.getScoreboardName(), remainingMs,
                session.voteA.time, session.voteA.side, session.voteA.ready,
                session.voteB.time, session.voteB.side, session.voteB.ready
        ));
        sendSafe(pB, new VoteStateS2CPayload(
                pA.getUUID(), pA.getScoreboardName(), remainingMs,
                session.voteB.time, session.voteB.side, session.voteB.ready,
                session.voteA.time, session.voteA.side, session.voteA.ready
        ));
    }

    private static void resolveVotingSession(MinecraftServer server, VotingSession session) {
        VOTING_SESSIONS.remove(session.playerA);
        VOTING_SESSIONS.remove(session.playerB);

        ServerPlayer pA = server.getPlayerList().getPlayer(session.playerA);
        ServerPlayer pB = server.getPlayerList().getPlayer(session.playerB);
        if (!hasMod(pA) || !hasMod(pB)) {
            VoteCloseS2CPayload close = new VoteCloseS2CPayload(
                    "message.twodchessmod.vote_cancelled_disconnect",
                    "Opponent disconnected during voting.",
                    ""
            );
            sendSafe(pA, close);
            sendSafe(pB, close);
            broadcastPlayerList(server, null);
            return;
        }

        TimeControl chosenTime = session.resolveTime();
        if (chosenTime == null) {
            VoteCloseS2CPayload close = new VoteCloseS2CPayload(
                    "message.twodchessmod.vote_failed_no_time",
                    "Could not start match: neither player chose a time control.",
                    ""
            );
            sendSafe(pA, close);
            sendSafe(pB, close);
            broadcastPlayerList(server, null);
            return;
        }

        UUID whiteId = session.resolveWhitePlayer();
        ServerPlayer white = whiteId.equals(session.playerA) ? pA : pB;
        ServerPlayer black = whiteId.equals(session.playerA) ? pB : pA;

        long startNow = System.currentTimeMillis();
        ActiveMatch match = new ActiveMatch(white.getUUID(), black.getUUID(), chosenTime, startNow);
        ACTIVE_MATCHES.put(white.getUUID(), match);
        ACTIVE_MATCHES.put(black.getUUID(), match);

        String fen = match.board.getFen();
        sendSafe(white, new ChessMatchStartS2CPayload(
                black.getScoreboardName(), true, fen,
                match.whiteTimeMs, match.blackTimeMs, match.incrementMs, match.lastMoveTimestampMs,
                match.timeControl.getId()
        ));
        sendSafe(black, new ChessMatchStartS2CPayload(
                white.getScoreboardName(), false, fen,
                match.whiteTimeMs, match.blackTimeMs, match.incrementMs, match.lastMoveTimestampMs,
                match.timeControl.getId()
        ));

        Component startMsg = Component.translatableWithFallback(
                "message.twodchessmod.match_started",
                "Chess match started: %s (White) vs %s (Black).",
                white.getScoreboardName(),
                black.getScoreboardName()
        );
        white.sendSystemMessage(startMsg);
        black.sendSystemMessage(startMsg);
        broadcastPlayerList(server, null);
    }

    public static int accept(
            MinecraftServer server,
            ServerPlayer target,
            ServerPlayer inviter,
            CommandSourceStack source
    ) {
        cleanupExpiredInvites();

        if (!hasMod(target)) {
            reportFailure(target, source, "message.twodchessmod.sender_no_mod",
                    "You need 2D Chess Mod installed to play online.", "");
            return 0;
        }
        if (!hasMod(inviter)) {
            reportFailure(target, source, "message.twodchessmod.player_no_mod",
                    "Player %s does not have 2D Chess Mod installed.", inviter.getScoreboardName());
            return 0;
        }

        InviteKey key = new InviteKey(inviter.getUUID(), target.getUUID());
        PendingInvite invite = PENDING_INVITES.get(key);
        if (invite == null) {
            reportFailure(target, source, "message.twodchessmod.invite_not_found",
                    "No active challenge from %s.", inviter.getScoreboardName());
            return 0;
        }

        if (isPlayerBusy(target.getUUID())) {
            reportFailure(target, source, "message.twodchessmod.already_in_match",
                    "You are already in an active chess match.", "");
            return 0;
        }
        if (isPlayerBusy(inviter.getUUID())) {
            reportFailure(target, source, "message.twodchessmod.target_in_match",
                    "Player %s is already in an active chess match.", inviter.getScoreboardName());
            return 0;
        }

        removeInvitesInvolving(server, inviter.getUUID());
        removeInvitesInvolving(server, target.getUUID());

        leaveSpectate(server, inviter);
        leaveSpectate(server, target);

        VotingSession session = new VotingSession(inviter.getUUID(), target.getUUID(), System.currentTimeMillis());
        VOTING_SESSIONS.put(inviter.getUUID(), session);
        VOTING_SESSIONS.put(target.getUUID(), session);

        sendVoteState(server, session);
        broadcastPlayerList(server, null);
        return 1;
    }

    public static int declineByName(MinecraftServer server, ServerPlayer target, String inviterName) {
        ServerPlayer inviter = server.getPlayerList().getPlayerByName(inviterName);
        if (inviter == null) {
            Iterator<Map.Entry<InviteKey, PendingInvite>> it = PENDING_INVITES.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<InviteKey, PendingInvite> e = it.next();
                if (e.getKey().targetId().equals(target.getUUID())
                        && e.getValue().inviterName().equalsIgnoreCase(inviterName)) {
                    it.remove();
                    sendSafe(target, new ChessInviteRemovedS2CPayload(e.getKey().inviterId(), false));
                }
            }
            return 0;
        }
        return decline(server, target, inviter, null);
    }

    public static int decline(
            MinecraftServer server,
            ServerPlayer target,
            ServerPlayer inviter,
            CommandSourceStack source
    ) {
        cleanupExpiredInvites();

        InviteKey key = new InviteKey(inviter.getUUID(), target.getUUID());
        PendingInvite removed = PENDING_INVITES.remove(key);
        if (removed == null) {
            reportFailure(target, source, "message.twodchessmod.invite_not_found",
                    "No active challenge from %s.", inviter.getScoreboardName());
            return 0;
        }

        sendSafe(target, new ChessInviteRemovedS2CPayload(inviter.getUUID(), false));

        Component targetMsg = Component.translatableWithFallback(
                "message.twodchessmod.invite_declined_target",
                "Declined chess challenge from %s.",
                inviter.getScoreboardName()
        );
        if (source != null) {
            source.sendSuccess(() -> targetMsg, false);
        } else {
            target.sendSystemMessage(targetMsg);
        }

        inviter.sendSystemMessage(Component.translatableWithFallback(
                "message.twodchessmod.invite_declined_inviter",
                "%s declined your chess challenge.",
                target.getScoreboardName()
        ));
        return 1;
    }

    public static void handleMove(MinecraftServer server, ServerPlayer player, String uciMove) {
        ActiveMatch match = ACTIVE_MATCHES.get(player.getUUID());
        if (match == null || match.finished) {
            sendError(player, "message.twodchessmod.not_in_match", "You are not in an active chess match.", "", false, "");
            return;
        }

        Side playerSide = player.getUUID().equals(match.whitePlayer) ? Side.WHITE : Side.BLACK;
        if (match.board.getSideToMove() != playerSide) {
            sendError(player, "message.twodchessmod.not_your_turn", "It is not your turn.", "", true, match.board.getFen());
            return;
        }

        long now = System.currentTimeMillis();
        if (match.timeControl.isTimed()) {
            long elapsed = Math.max(0L, now - match.lastMoveTimestampMs);
            long remaining = (playerSide == Side.WHITE ? match.whiteTimeMs : match.blackTimeMs) - elapsed;
            if (remaining <= 0L) {
                handleTimeout(server, match, playerSide, now);
                return;
            }
        }

        String normalized = uciMove == null ? "" : uciMove.trim().toLowerCase(Locale.ROOT);
        Move chosenMove = null;
        for (Move legal : match.board.legalMoves()) {
            if (legal.toString().toLowerCase(Locale.ROOT).equals(normalized)) {
                chosenMove = legal;
                break;
            }
        }

        if (chosenMove == null) {
            sendError(player, "message.twodchessmod.illegal_move", "Illegal move.", "", true, match.board.getFen());
            return;
        }

        boolean isCapture = ChessNotationHelper.isCaptureMove(match.board, chosenMove.getFrom(), chosenMove.getTo());
        String sanBase = ChessNotationHelper.formatSanBase(match.board, chosenMove, isCapture);

        if (!match.board.doMove(chosenMove)) {
            sendError(player, "message.twodchessmod.illegal_move", "Illegal move.", "", true, match.board.getFen());
            return;
        }

        boolean isCheck = match.board.isKingAttacked();
        boolean isMate = match.board.isMated();
        match.lastFrom = chosenMove.getFrom().toString().toLowerCase(Locale.ROOT);
        match.lastTo = chosenMove.getTo().toString().toLowerCase(Locale.ROOT);
        match.moveHistory.add(ChessNotationHelper.formatMoveNotation(
                chosenMove.getFrom(),
                chosenMove.getTo(),
                chosenMove.getPromotion().getPieceType(),
                isCheck,
                isMate
        ));
        match.sanHistory.add(sanBase + (isMate ? "#" : (isCheck ? "+" : "")));

        String statusCode;
        String winnerSide = "";
        if (match.board.isMated()) {
            statusCode = MatchStatus.CHECKMATE.name();
            winnerSide = match.board.getSideToMove().flip().name();
        } else if (match.board.isStaleMate()) {
            statusCode = MatchStatus.STALEMATE.name();
        } else if (match.board.isDraw()) {
            statusCode = MatchStatus.DRAW.name();
        } else {
            statusCode = MatchStatus.PLAYING.name();
        }

        if (match.timeControl.isTimed()) {
            long elapsed = Math.max(0L, now - match.lastMoveTimestampMs);
            long updated = Math.max(0L, (playerSide == Side.WHITE ? match.whiteTimeMs : match.blackTimeMs) - elapsed);
            if (MatchStatus.PLAYING.name().equals(statusCode)) {
                updated += match.incrementMs;
            }
            if (playerSide == Side.WHITE) {
                match.whiteTimeMs = updated;
            } else {
                match.blackTimeMs = updated;
            }
            match.lastMoveTimestampMs = now;
        }

        ServerPlayer white = server.getPlayerList().getPlayer(match.whitePlayer);
        ServerPlayer black = server.getPlayerList().getPlayer(match.blackPlayer);

        if (match.drawOfferFrom != null) {
            match.drawOfferFrom = null;
            sendSafe(white, new ChessDrawOfferS2CPayload(""));
            sendSafe(black, new ChessDrawOfferS2CPayload(""));
        }

        ChessMatchUpdateS2CPayload update = new ChessMatchUpdateS2CPayload(
                match.board.getFen(),
                chosenMove.getFrom().toString().toLowerCase(Locale.ROOT),
                chosenMove.getTo().toString().toLowerCase(Locale.ROOT),
                statusCode,
                winnerSide,
                match.whiteTimeMs,
                match.blackTimeMs,
                match.incrementMs,
                match.lastMoveTimestampMs
        );

        sendToMatchAndSpectators(server, match, update);

        if (!MatchStatus.PLAYING.name().equals(statusCode)) {
            finishMatch(match);
            broadcastPlayerList(server, null);
        }
    }

    public static int offerDraw(MinecraftServer server, ServerPlayer player, CommandSourceStack source) {
        ActiveMatch match = ACTIVE_MATCHES.get(player.getUUID());
        if (match == null || match.finished) {
            reportFailure(player, source, "message.twodchessmod.not_in_match",
                    "You are not in an active chess match.", "");
            return 0;
        }

        UUID opponentId = player.getUUID().equals(match.whitePlayer) ? match.blackPlayer : match.whitePlayer;
        if (player.getUUID().equals(match.drawOfferFrom)) {
            reportFailure(player, source, "message.twodchessmod.draw_offer_already_sent",
                    "You already offered a draw.", "");
            return 0;
        }
        if (opponentId.equals(match.drawOfferFrom)) {
            return respondDraw(server, player, true, source);
        }

        ServerPlayer opponent = server.getPlayerList().getPlayer(opponentId);
        if (opponent == null) {
            return 0;
        }

        match.drawOfferFrom = player.getUUID();
        sendSafe(opponent, new ChessDrawOfferS2CPayload(player.getScoreboardName()));

        Component sentMsg = Component.translatableWithFallback(
                "message.twodchessmod.draw_offer_sent",
                "Draw offer sent to %s.",
                opponent.getScoreboardName()
        );
        if (source != null) {
            source.sendSuccess(() -> sentMsg, false);
        } else {
            player.sendSystemMessage(sentMsg);
        }

        MutableComponent offerMsg = Component.translatableWithFallback(
                "message.twodchessmod.draw_offer_received",
                "%s offers a draw.",
                player.getScoreboardName()
        ).copy();

        MutableComponent acceptBtn = Component.translatableWithFallback(
                "message.twodchessmod.invite_accept_btn",
                "[Accept]"
        ).setStyle(Style.EMPTY
                .withColor(ChatFormatting.GREEN)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/chess acceptdraw"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatableWithFallback("gui.twodchessmod.draw_accept", "Accept")))
        );

        MutableComponent declineBtn = Component.translatableWithFallback(
                "message.twodchessmod.invite_decline_btn",
                "[Decline]"
        ).setStyle(Style.EMPTY
                .withColor(ChatFormatting.RED)
                .withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/chess declinedraw"))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.translatableWithFallback("gui.twodchessmod.draw_decline", "Decline")))
        );

        opponent.sendSystemMessage(offerMsg.append(" ").append(acceptBtn).append(" ").append(declineBtn));
        return 1;
    }

    public static int respondDraw(
            MinecraftServer server,
            ServerPlayer player,
            boolean accept,
            CommandSourceStack source
    ) {
        ActiveMatch match = ACTIVE_MATCHES.get(player.getUUID());
        if (match == null || match.finished) {
            reportFailure(player, source, "message.twodchessmod.not_in_match",
                    "You are not in an active chess match.", "");
            return 0;
        }

        if (match.drawOfferFrom == null || match.drawOfferFrom.equals(player.getUUID())) {
            reportFailure(player, source, "message.twodchessmod.no_draw_offer",
                    "There is no active draw offer.", "");
            return 0;
        }

        UUID offererId = match.drawOfferFrom;
        ServerPlayer offerer = server.getPlayerList().getPlayer(offererId);
        match.drawOfferFrom = null;

        sendSafe(player, new ChessDrawOfferS2CPayload(""));
        sendSafe(offerer, new ChessDrawOfferS2CPayload(""));

        if (accept) {
            freezeClocksAtEnd(match, System.currentTimeMillis());
            finishMatch(match);
            broadcastPlayerList(server, null);

            ChessMatchUpdateS2CPayload update = new ChessMatchUpdateS2CPayload(
                    match.board.getFen(),
                    "",
                    "",
                    MatchStatus.DRAW_AGREED.name(),
                    "",
                    match.whiteTimeMs,
                    match.blackTimeMs,
                    match.incrementMs,
                    match.lastMoveTimestampMs
            );
            sendToMatchAndSpectators(server, match, update);

            Component msg = Component.translatableWithFallback(
                    "message.twodchessmod.draw_accepted",
                    "Draw agreed! The match ended in a draw."
            );
            if (source != null) {
                source.sendSuccess(() -> msg, false);
            } else {
                player.sendSystemMessage(msg);
            }
            if (offerer != null) {
                offerer.sendSystemMessage(msg);
            }
        } else {
            Component selfMsg = Component.translatableWithFallback(
                    "message.twodchessmod.draw_declined_self",
                    "You declined the draw offer."
            );
            if (source != null) {
                source.sendSuccess(() -> selfMsg, false);
            } else {
                player.sendSystemMessage(selfMsg);
            }
            if (offerer != null) {
                offerer.sendSystemMessage(Component.translatableWithFallback(
                        "message.twodchessmod.draw_declined_opponent",
                        "%s declined your draw offer.",
                        player.getScoreboardName()
                ));
            }
        }
        return 1;
    }

    public static int resign(MinecraftServer server, ServerPlayer player, CommandSourceStack source) {
        ActiveMatch match = ACTIVE_MATCHES.get(player.getUUID());
        if (match == null || match.finished) {
            reportFailure(player, source, "message.twodchessmod.not_in_match",
                    "You are not in an active chess match.", "");
            return 0;
        }

        boolean playerIsWhite = player.getUUID().equals(match.whitePlayer);
        String winnerSide = playerIsWhite ? "BLACK" : "WHITE";
        UUID opponentUuid = playerIsWhite ? match.blackPlayer : match.whitePlayer;
        ServerPlayer opponent = server.getPlayerList().getPlayer(opponentUuid);

        freezeClocksAtEnd(match, System.currentTimeMillis());
        match.drawOfferFrom = null;
        finishMatch(match);
        broadcastPlayerList(server, null);

        ChessMatchUpdateS2CPayload update = new ChessMatchUpdateS2CPayload(
                match.board.getFen(),
                "",
                "",
                MatchStatus.RESIGN.name(),
                winnerSide,
                match.whiteTimeMs,
                match.blackTimeMs,
                match.incrementMs,
                match.lastMoveTimestampMs
        );
        sendToMatchAndSpectators(server, match, update);

        Component selfMsg = Component.translatableWithFallback(
                "message.twodchessmod.resigned_self",
                "You resigned the chess match."
        );
        if (source != null) {
            source.sendSuccess(() -> selfMsg, false);
        } else {
            player.sendSystemMessage(selfMsg);
        }

        if (opponent != null) {
            opponent.sendSystemMessage(Component.translatableWithFallback(
                    "message.twodchessmod.opponent_resigned",
                    "%s resigned. You win!",
                    player.getScoreboardName()
            ));
        }
        return 1;
    }

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player) {
        LAST_LIST_REQUEST.remove(player.getUUID());
        PRIVACY_SETTINGS.remove(player.getUUID());
        LAST_INVITE_GLOBAL.remove(player.getUUID());
        LAST_INVITE_TO_TARGET.keySet().removeIf(k ->
                k.inviterId().equals(player.getUUID()) || k.targetId().equals(player.getUUID()));
        leaveSpectate(server, player);
        removeInvitesInvolving(server, player.getUUID());
        VotingSession voting = VOTING_SESSIONS.remove(player.getUUID());
        if (voting != null) {
            UUID oppId = voting.getOpponent(player.getUUID());
            VOTING_SESSIONS.remove(oppId);
            ServerPlayer opp = server.getPlayerList().getPlayer(oppId);
            if (opp != null) {
                sendSafe(opp, new VoteCloseS2CPayload(
                        "message.twodchessmod.vote_cancelled_disconnect",
                        "%s disconnected during voting.",
                        player.getScoreboardName()
                ));
            }
        }

        ActiveMatch match = ACTIVE_MATCHES.get(player.getUUID());
        if (match == null || match.finished) {
            broadcastPlayerList(server, player.getUUID());
            return;
        }

        boolean playerIsWhite = player.getUUID().equals(match.whitePlayer);
        String winnerSide = playerIsWhite ? "BLACK" : "WHITE";
        UUID opponentUuid = playerIsWhite ? match.blackPlayer : match.whitePlayer;

        freezeClocksAtEnd(match, System.currentTimeMillis());
        match.drawOfferFrom = null;
        finishMatch(match);

        ChessMatchUpdateS2CPayload update = new ChessMatchUpdateS2CPayload(
                match.board.getFen(),
                "",
                "",
                MatchStatus.DISCONNECT.name(),
                winnerSide,
                match.whiteTimeMs,
                match.blackTimeMs,
                match.incrementMs,
                match.lastMoveTimestampMs
        );

        ServerPlayer opponent = server.getPlayerList().getPlayer(opponentUuid);
        if (opponent != null) {
            sendSafe(opponent, update);
            opponent.sendSystemMessage(Component.translatableWithFallback(
                    "message.twodchessmod.opponent_disconnected",
                    "%s disconnected. You win!",
                    player.getScoreboardName()
            ));
        }
        for (UUID specId : match.spectators) {
            sendSafe(server.getPlayerList().getPlayer(specId), update);
        }

        broadcastPlayerList(server, player.getUUID());
    }

    public static int spectateByName(MinecraftServer server, ServerPlayer spectator, String targetName) {
        String trimmed = targetName == null ? "" : targetName.trim();
        ServerPlayer target = server.getPlayerList().getPlayerByName(trimmed);
        if (target == null) {
            sendError(spectator, "message.twodchessmod.player_not_found", "Player %s is not online.", trimmed, false, "");
            return 0;
        }
        return spectate(server, spectator, target, null);
    }

    public static int spectate(
            MinecraftServer server,
            ServerPlayer spectator,
            ServerPlayer target,
            CommandSourceStack source
    ) {
        if (!hasMod(spectator)) {
            reportFailure(spectator, source, "message.twodchessmod.sender_no_mod",
                    "You need 2D Chess Mod installed to play online.", "");
            return 0;
        }
        if (isPlayerBusy(spectator.getUUID())) {
            reportFailure(spectator, source, "message.twodchessmod.already_in_match",
                    "You are already in an active chess match.", "");
            return 0;
        }
        ActiveMatch match = ACTIVE_MATCHES.get(target.getUUID());
        if (match == null || match.finished) {
            reportFailure(spectator, source, "message.twodchessmod.target_not_in_match",
                    "Player %s is not in an active chess match.", target.getScoreboardName());
            return 0;
        }

        leaveSpectate(server, spectator);
        match.spectators.add(spectator.getUUID());
        SPECTATING_MATCHES.put(spectator.getUUID(), match);

        ServerPlayer white = server.getPlayerList().getPlayer(match.whitePlayer);
        ServerPlayer black = server.getPlayerList().getPlayer(match.blackPlayer);
        String whiteName = white != null ? white.getScoreboardName() : "White";
        String blackName = black != null ? black.getScoreboardName() : "Black";

        sendSafe(spectator, new ChessSpectateStartS2CPayload(
                whiteName,
                match.whitePlayer,
                blackName,
                match.blackPlayer,
                match.board.getFen(),
                match.lastFrom,
                match.lastTo,
                List.copyOf(match.moveHistory),
                List.copyOf(match.sanHistory),
                match.whiteTimeMs,
                match.blackTimeMs,
                match.incrementMs,
                match.lastMoveTimestampMs,
                match.timeControl.getId()
        ));
        return 1;
    }

    public static void leaveSpectate(MinecraftServer server, ServerPlayer player) {
        if (player == null) {
            return;
        }
        ActiveMatch prev = SPECTATING_MATCHES.remove(player.getUUID());
        if (prev != null) {
            prev.spectators.remove(player.getUUID());
        }
    }

    private static void finishMatch(ActiveMatch match) {
        match.finished = true;
        ACTIVE_MATCHES.remove(match.whitePlayer);
        ACTIVE_MATCHES.remove(match.blackPlayer);
    }

    private static void removeInvitesInvolving(MinecraftServer server, UUID playerId) {
        Iterator<Map.Entry<InviteKey, PendingInvite>> it = PENDING_INVITES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<InviteKey, PendingInvite> entry = it.next();
            InviteKey key = entry.getKey();
            if (key.inviterId().equals(playerId) || key.targetId().equals(playerId)) {
                it.remove();
                if (server != null) {
                    ServerPlayer targetPlayer = server.getPlayerList().getPlayer(key.targetId());
                    if (targetPlayer != null) {
                        sendSafe(targetPlayer, new ChessInviteRemovedS2CPayload(key.inviterId(), false));
                    }
                }
            }
        }
    }

    private static boolean hasMod(ServerPlayer player) {
        return player != null && ServerPlayNetworking.canSend(player, ChessMatchStartS2CPayload.TYPE);
    }

    private static void sendSafe(ServerPlayer player, CustomPacketPayload payload) {
        if (player != null && ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static void sendError(
            ServerPlayer player,
            String key,
            String fallback,
            String arg,
            boolean resyncFen,
            String fen
    ) {
        if (player != null && ServerPlayNetworking.canSend(player, ChessErrorS2CPayload.TYPE)) {
            ServerPlayNetworking.send(player, new ChessErrorS2CPayload(key, fallback, arg, resyncFen, fen));
        } else if (player != null) {
            player.sendSystemMessage(arg.isEmpty()
                    ? Component.translatableWithFallback(key, fallback)
                    : Component.translatableWithFallback(key, fallback, arg));
        }
    }

    private static void reportFailure(
            ServerPlayer player,
            CommandSourceStack source,
            String key,
            String fallback,
            String arg
    ) {
        Component msg = arg.isEmpty()
                ? Component.translatableWithFallback(key, fallback)
                : Component.translatableWithFallback(key, fallback, arg);
        if (source != null) {
            source.sendFailure(msg);
        } else {
            sendError(player, key, fallback, arg, false, "");
        }
    }
}