package io.github.hex00.twodchessmod.server;

import com.github.bhlangonijr.chesslib.Side;
import io.github.hex00.twodchessmod.chess.TimeControl;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class VotingSession {
    public static final long DURATION_MS = 30_000L;

    public static final class PlayerVote {
        public TimeControl time = null;
        public Side side = null;
        public boolean ready = false;
    }

    public final UUID playerA;
    public final UUID playerB;
    public final long endTimeMs;
    public final PlayerVote voteA = new PlayerVote();
    public final PlayerVote voteB = new PlayerVote();

    public VotingSession(UUID playerA, UUID playerB, long nowMs) {
        this.playerA = playerA;
        this.playerB = playerB;
        this.endTimeMs = nowMs + DURATION_MS;
    }

    public UUID getOpponent(UUID playerId) {
        return playerA.equals(playerId) ? playerB : playerA;
    }

    public PlayerVote getVote(UUID playerId) {
        if (playerA.equals(playerId)) {
            return voteA;
        }
        if (playerB.equals(playerId)) {
            return voteB;
        }
        return null;
    }

    public PlayerVote getOpponentVote(UUID playerId) {
        if (playerA.equals(playerId)) {
            return voteB;
        }
        if (playerB.equals(playerId)) {
            return voteA;
        }
        return null;
    }

    public long getRemainingMs(long nowMs) {
        return Math.max(0L, endTimeMs - nowMs);
    }

    public boolean isExpired(long nowMs) {
        return nowMs >= endTimeMs;
    }

    public boolean areBothReady() {
        return voteA.ready && voteB.ready;
    }

    public TimeControl resolveTime() {
        if (voteA.time == null && voteB.time == null) {
            return null;
        }
        if (voteA.time != null && voteB.time == null) {
            return voteA.time;
        }
        if (voteA.time == null) {
            return voteB.time;
        }
        if (voteA.time == voteB.time) {
            return voteA.time;
        }
        return ThreadLocalRandom.current().nextBoolean() ? voteA.time : voteB.time;
    }

    public UUID resolveWhitePlayer() {
        if (voteA.side != null && voteB.side != null) {
            if (voteA.side != voteB.side) {
                return voteA.side == Side.WHITE ? playerA : playerB;
            }
            return ThreadLocalRandom.current().nextBoolean() ? playerA : playerB;
        }
        if (voteA.side != null) {
            return voteA.side == Side.WHITE ? playerA : playerB;
        }
        if (voteB.side != null) {
            return voteB.side == Side.WHITE ? playerB : playerA;
        }
        return ThreadLocalRandom.current().nextBoolean() ? playerA : playerB;
    }
}