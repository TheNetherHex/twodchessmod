package io.github.hex00.twodchessmod.client;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.CastleRight;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Side;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChessBot {
    private static final int INF = 1_000_000;
    private static final int MATE_SCORE = 100_000;
    private static final int MATE_THRESHOLD = 90_000;
    private static final int MAX_PLY = 64;
    private static final int QUIESCENCE_MAX_DEPTH = 7;
    private static final int SCRATCH_PLIES = MAX_PLY + QUIESCENCE_MAX_DEPTH + 4;

    private static final int TT_SIZE = 1 << 17; // 131_072
    private static final int TT_MASK = TT_SIZE - 1;
    private static final byte TT_EXACT = 0;
    private static final byte TT_LOWER = 1;
    private static final byte TT_UPPER = 2;

    private static final byte PROFILE_MASTER = 1;
    private static final byte PROFILE_GM = 2;

    private static final Square[] SQUARES = new Square[64];

    static {
        for (int rank = 0; rank < 8; rank++) {
            for (int file = 0; file < 8; file++) {
                String name = "" + (char) ('A' + file) + (char) ('1' + rank);
                SQUARES[rank * 8 + file] = Square.valueOf(name);
            }
        }
    }

    private static final int[][] PAWN_MG_PST = {
            {  0,  0,  0,  0,  0,  0,  0,  0 },
            { 50, 50, 50, 50, 50, 50, 50, 50 },
            { 10, 10, 20, 30, 30, 20, 10, 10 },
            {  5,  5, 10, 27, 27, 10,  5,  5 },
            {  0,  0,  0, 22, 22,  0,  0,  0 },
            {  5, -5,-10,  0,  0,-10, -5,  5 },
            {  5, 10, 10,-22,-22, 10, 10,  5 },
            {  0,  0,  0,  0,  0,  0,  0,  0 }
    };

    private static final int[][] PAWN_EG_PST = {
            {  0,  0,  0,  0,  0,  0,  0,  0 },
            { 80, 80, 80, 80, 80, 80, 80, 80 },
            { 50, 50, 50, 50, 50, 50, 50, 50 },
            { 30, 30, 30, 30, 30, 30, 30, 30 },
            { 15, 15, 15, 15, 15, 15, 15, 15 },
            {  5,  5,  5,  5,  5,  5,  5,  5 },
            {  0,  0,  0,  0,  0,  0,  0,  0 },
            {  0,  0,  0,  0,  0,  0,  0,  0 }
    };

    private static final int[][] KNIGHT_PST = {
            {-50,-40,-30,-30,-30,-30,-40,-50 },
            {-40,-20,  0,  0,  0,  0,-20,-40 },
            {-30,  0, 10, 15, 15, 10,  0,-30 },
            {-30,  5, 15, 20, 20, 15,  5,-30 },
            {-30,  0, 15, 20, 20, 15,  0,-30 },
            {-30,  5, 10, 15, 15, 10,  5,-30 },
            {-40,-20,  0,  5,  5,  0,-20,-40 },
            {-50,-40,-30,-30,-30,-30,-40,-50 }
    };

    private static final int[][] BISHOP_PST = {
            {-20,-10,-10,-10,-10,-10,-10,-20 },
            {-10,  0,  0,  0,  0,  0,  0,-10 },
            {-10,  0,  5, 10, 10,  5,  0,-10 },
            {-10,  5,  5, 10, 10,  5,  5,-10 },
            {-10,  0, 10, 10, 10, 10,  0,-10 },
            {-10, 10, 10, 10, 10, 10, 10,-10 },
            {-10,  5,  0,  0,  0,  0,  5,-10 },
            {-20,-10,-10,-10,-10,-10,-10,-20 }
    };

    private static final int[][] ROOK_PST = {
            {  0,  0,  0,  0,  0,  0,  0,  0 },
            {  5, 10, 10, 10, 10, 10, 10,  5 },
            { -5,  0,  0,  0,  0,  0,  0, -5 },
            { -5,  0,  0,  0,  0,  0,  0, -5 },
            { -5,  0,  0,  0,  0,  0,  0, -5 },
            { -5,  0,  0,  0,  0,  0,  0, -5 },
            { -5,  0,  0,  0,  0,  0,  0, -5 },
            {  0,  0,  0,  5,  5,  0,  0,  0 }
    };

    private static final int[][] QUEEN_PST = {
            {-20,-10,-10, -5, -5,-10,-10,-20 },
            {-10,  0,  0,  0,  0,  0,  0,-10 },
            {-10,  0,  5,  5,  5,  5,  0,-10 },
            { -5,  0,  5,  5,  5,  5,  0, -5 },
            {  0,  0,  5,  5,  5,  5,  0, -5 },
            {-10,  5,  5,  5,  5,  5,  0,-10 },
            {-10,  0,  5,  0,  0,  0,  0,-10 },
            {-20,-10,-10, -5, -5,-10,-10,-20 }
    };

    private static final int[][] KING_MG_PST = {
            {-30,-40,-40,-50,-50,-40,-40,-30 },
            {-30,-40,-40,-50,-50,-40,-40,-30 },
            {-30,-40,-40,-50,-50,-40,-40,-30 },
            {-30,-40,-40,-50,-50,-40,-40,-30 },
            {-20,-30,-30,-40,-40,-30,-30,-20 },
            {-10,-20,-20,-20,-20,-20,-20,-10 },
            { 20, 20,  0,  0,  0,  0, 20, 20 },
            { 20, 30, 10,  0,  0, 10, 30, 20 }
    };

    private static final int[][] KING_EG_PST = {
            {-50,-40,-30,-20,-20,-30,-40,-50 },
            {-30,-20,-10,  0,  0,-10,-20,-30 },
            {-30,-10, 20, 30, 30, 20,-10,-30 },
            {-30,-10, 30, 40, 40, 30,-10,-30 },
            {-30,-10, 30, 40, 40, 30,-10,-30 },
            {-30,-10, 20, 30, 30, 20,-10,-30 },
            {-30,-30,  0,  0,  0,  0,-30,-30 },
            {-50,-30,-30,-30,-30,-30,-30,-50 }
    };

    private static final TranspositionTable SHARED_TT = new TranspositionTable();
    private static final AtomicInteger SEARCH_GENERATION = new AtomicInteger(0);
    private static final Object SEARCH_LOCK = new Object();

    private ChessBot() {
    }

    private static final class SearchTimeoutException extends RuntimeException {
        static final SearchTimeoutException INSTANCE = new SearchTimeoutException();

        private SearchTimeoutException() {
            super(null, null, false, false);
        }
    }

    private static final class TranspositionTable {
        final long[] keys = new long[TT_SIZE];
        final int[] scores = new int[TT_SIZE];
        final byte[] depths = new byte[TT_SIZE];
        final byte[] flags = new byte[TT_SIZE];
        final byte[] generations = new byte[TT_SIZE];
        final byte[] evalProfiles = new byte[TT_SIZE];
        final Move[] bestMoves = new Move[TT_SIZE];
        byte currentGen = 1;

        void nextGeneration() {
            currentGen++;
            if (currentGen == 0) {
                currentGen = 1;
            }
        }
    }

    private record ScoredMove(Move move, int score) {
    }

    private static final class SearchContext {
        final boolean useQuiescence;
        final boolean useTT;
        final boolean useKillers;
        final boolean useHistory;
        final boolean usePVS;
        final boolean useLMR;
        final boolean useEndgameEval;
        final boolean useKingSafety;
        final byte evalProfile;
        final int searchToken;

        final TranspositionTable tt;
        final Move[][] killers;
        final int[][][] history;
        final int[][] orderScores = new int[SCRATCH_PLIES][256];
        @SuppressWarnings("unchecked")
        final List<Move>[] qCandidates = new ArrayList[SCRATCH_PLIES];

        long deadlineMs;
        boolean checkTime;
        long nodes;

        SearchContext(
                boolean useQuiescence,
                boolean useTT,
                boolean useKillers,
                boolean useHistory,
                boolean usePVS,
                boolean useLMR,
                boolean useEndgameEval,
                boolean useKingSafety,
                byte evalProfile,
                int searchToken
        ) {
            this.useQuiescence = useQuiescence;
            this.useTT = useTT;
            this.useKillers = useKillers;
            this.useHistory = useHistory;
            this.usePVS = usePVS;
            this.useLMR = useLMR;
            this.useEndgameEval = useEndgameEval;
            this.useKingSafety = useKingSafety;
            this.evalProfile = evalProfile;
            this.searchToken = searchToken;
            this.tt = useTT ? SHARED_TT : null;
            this.killers = useKillers ? new Move[MAX_PLY][2] : null;
            this.history = useHistory ? new int[2][64][64] : null;
            for (int i = 0; i < SCRATCH_PLIES; i++) {
                this.qCandidates[i] = new ArrayList<>(32);
            }
        }

        void checkTimeout() {
            if ((++nodes & 1023L) == 0L) {
                if (SEARCH_GENERATION.get() != searchToken) {
                    throw SearchTimeoutException.INSTANCE;
                }
                if (checkTime && System.currentTimeMillis() >= deadlineMs) {
                    throw SearchTimeoutException.INSTANCE;
                }
            }
        }
    }

    private static final class RootResult {
        final List<ScoredMove> scoredMoves;
        final Move bestMove;
        final int bestScore;

        RootResult(List<ScoredMove> scoredMoves, Move bestMove, int bestScore) {
            this.scoredMoves = scoredMoves;
            this.bestMove = bestMove;
            this.bestScore = bestScore;
        }
    }

    public static Move findBestMove(String fen, BotDifficulty difficulty, long botTimeLimitMs) {
        final int myToken = SEARCH_GENERATION.incrementAndGet();

        synchronized (SEARCH_LOCK) {
            if (SEARCH_GENERATION.get() != myToken) {
                return null;
            }

            Board board = new Board();
            board.loadFromFen(fen);

            List<Move> rootMoves = new ArrayList<>(board.legalMoves());
            if (rootMoves.isEmpty()) {
                return null;
            }
            if (rootMoves.size() == 1) {
                return rootMoves.get(0);
            }

            int fullMoveNumber = parseFullMoveNumber(fen);

            return switch (difficulty) {
                case WOOD -> {
                    if (ThreadLocalRandom.current().nextInt(100) < 35) {
                        yield rootMoves.get(ThreadLocalRandom.current().nextInt(rootMoves.size()));
                    }
                    SearchContext ctx = new SearchContext(false, false, false, false, false, false, false, false, (byte) 0, myToken);
                    RootResult res = searchRoot(board, rootMoves, 1, null, 300, ctx);
                    yield pickNoisyMove(res, 300, true);
                }
                case NOVICE -> {
                    SearchContext ctx = new SearchContext(true, false, false, false, false, false, false, false, (byte) 0, myToken);
                    RootResult res = searchRoot(board, rootMoves, 1, null, 95, ctx);
                    yield pickNoisyMove(res, 95, false);
                }
                case APPRENTICE -> {
                    SearchContext ctx = new SearchContext(true, false, false, false, false, false, false, false, (byte) 0, myToken);
                    RootResult res = searchRoot(board, rootMoves, 2, null, 50, ctx);
                    yield pickNoisyMove(res, 50, false);
                }
                case AMATEUR -> {
                    SearchContext ctx = new SearchContext(true, false, false, false, false, false, false, false, (byte) 0, myToken);
                    RootResult res = searchRoot(board, rootMoves, 2, null, 15, ctx);
                    yield pickNoisyMove(res, 15, false);
                }
                case CLUB -> {
                    SearchContext ctx = new SearchContext(true, false, false, false, false, false, false, false, (byte) 0, myToken);
                    RootResult res = searchRoot(board, rootMoves, 3, null, 0, ctx);
                    yield res.bestMove;
                }
                case CANDIDATE -> {
                    int openingWindow = fullMoveNumber == 1 ? 22 : 0;
                    yield runIterativeDeepening(board, rootMoves, 4, botTimeLimitMs, openingWindow,
                            new SearchContext(true, false, false, false, true, false, false, false, (byte) 0, myToken));
                }
                case MASTER -> {
                    SHARED_TT.nextGeneration();
                    yield runIterativeDeepening(board, rootMoves, 5, botTimeLimitMs, 0,
                            new SearchContext(true, true, true, true, true, false, true, false, PROFILE_MASTER, myToken));
                }
                case GRANDMASTER -> {
                    SHARED_TT.nextGeneration();
                    long gmTime = Math.max(botTimeLimitMs, 2500L);
                    yield runIterativeDeepening(board, rootMoves, 8, gmTime, 0,
                            new SearchContext(true, true, true, true, true, true, true, true, PROFILE_GM, myToken));
                }
            };
        }
    }

    private static Move runIterativeDeepening(
            Board board,
            List<Move> rootMoves,
            int maxDepth,
            long timeLimitMs,
            int openingWindow,
            SearchContext ctx
    ) {
        long startMs = System.currentTimeMillis();
        ctx.deadlineMs = startMs + Math.max(250L, timeLimitMs);

        ctx.checkTime = false;
        RootResult lastCompleted = searchRoot(board, rootMoves, 1, null, 0, ctx);
        Move bestMove = lastCompleted.bestMove;

        ctx.checkTime = true;
        for (int depth = 2; depth <= maxDepth; depth++) {
            if (System.currentTimeMillis() >= ctx.deadlineMs || lastCompleted.bestScore >= MATE_THRESHOLD) {
                break;
            }
            int window = (depth == maxDepth && openingWindow > 0) ? openingWindow : 0;
            try {
                RootResult result = searchRoot(board, rootMoves, depth, bestMove, window, ctx);
                lastCompleted = result;
                bestMove = result.bestMove;
            } catch (SearchTimeoutException ignored) {
                break;
            }
        }

        if (openingWindow > 0 && lastCompleted.bestScore < MATE_THRESHOLD) {
            return pickFromTopWindow(lastCompleted, openingWindow);
        }
        return bestMove;
    }

    private static Move pickNoisyMove(RootResult result, int noiseAmplitude, boolean allowThrowMate) {
        if (result.scoredMoves.isEmpty()) {
            return result.bestMove;
        }
        if (!allowThrowMate && result.bestScore >= MATE_THRESHOLD) {
            return result.bestMove;
        }

        Move chosen = result.bestMove;
        int bestChoiceScore = -INF;
        for (ScoredMove sm : result.scoredMoves) {
            if (!allowThrowMate && sm.score() >= MATE_THRESHOLD) {
                return sm.move();
            }
            int noise = ThreadLocalRandom.current().nextInt(-noiseAmplitude, noiseAmplitude + 1);
            int noisy = sm.score() + noise;
            if (noisy > bestChoiceScore) {
                bestChoiceScore = noisy;
                chosen = sm.move();
            }
        }
        return chosen;
    }

    private static Move pickFromTopWindow(RootResult result, int window) {
        int threshold = result.bestScore - window;
        List<Move> candidates = new ArrayList<>(3);
        for (ScoredMove sm : result.scoredMoves) {
            if (sm.score() >= threshold) {
                candidates.add(sm.move());
                if (candidates.size() >= 3) {
                    break;
                }
            }
        }
        if (candidates.size() <= 1) {
            return result.bestMove;
        }
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private static RootResult searchRoot(
            Board board,
            List<Move> baseMoves,
            int depth,
            Move preferredFirst,
            int windowOffset,
            SearchContext ctx
    ) {
        List<Move> moves = new ArrayList<>(baseMoves);
        Move ttMove = preferredFirst != null ? preferredFirst : probeTTMove(board, ctx);
        orderMoves(board, moves, ttMove, 0, ctx);

        List<ScoredMove> scoredMoves = new ArrayList<>(moves.size());
        Move bestMove = moves.get(0);
        int bestScore = -INF;
        int alpha = -INF;
        int beta = INF;

        for (Move move : moves) {
            ctx.checkTimeout();

            int score;
            board.doMove(move);
            try {
                int nextDepth = depth - 1;
                if (nextDepth == 0 && board.isKingAttacked()) {
                    nextDepth = 1;
                }
                score = -negamax(board, nextDepth, 1, -beta, -alpha, ctx);
            } finally {
                board.undoMove();
            }

            scoredMoves.add(new ScoredMove(move, score));
            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
                if (windowOffset <= 0) {
                    alpha = Math.max(alpha, bestScore);
                } else if (depth > 2) {
                    alpha = Math.max(alpha, bestScore - windowOffset - 1);
                }
            }
        }

        storeTT(board, depth, bestScore, TT_EXACT, bestMove, 0, ctx);
        return new RootResult(scoredMoves, bestMove, bestScore);
    }

    private static int negamax(Board board, int depth, int ply, int alpha, int beta, SearchContext ctx) {
        ctx.checkTimeout();

        if (ply > 0 && (board.getHalfMoveCounter() >= 100 || board.isRepetition() || board.isInsufficientMaterial())) {
            return 0;
        }

        int alphaOrig = alpha;
        Move ttMove = null;

        if (ctx.useTT) {
            long key = board.getZobristKey();
            int idx = (int) (key & TT_MASK);
            TranspositionTable tt = ctx.tt;
            if (tt.keys[idx] == key && tt.evalProfiles[idx] == ctx.evalProfile) {
                ttMove = tt.bestMoves[idx];
                if (tt.depths[idx] >= depth) {
                    int ttScore = scoreFromTT(tt.scores[idx], ply);
                    byte flag = tt.flags[idx];
                    if (flag == TT_EXACT) {
                        return ttScore;
                    } else if (flag == TT_LOWER) {
                        alpha = Math.max(alpha, ttScore);
                    } else if (flag == TT_UPPER) {
                        beta = Math.min(beta, ttScore);
                    }
                    if (alpha >= beta) {
                        return ttScore;
                    }
                }
            }
        }

        if (depth <= 0) {
            if (ctx.useQuiescence) {
                return quiescence(board, alpha, beta, ply, QUIESCENCE_MAX_DEPTH, ctx);
            }
            if (board.isKingAttacked() && board.legalMoves().isEmpty()) {
                return -MATE_SCORE + ply;
            }
            return evaluate(board, ctx);
        }

        List<Move> moves = board.legalMoves();
        if (moves.isEmpty()) {
            return board.isKingAttacked() ? (-MATE_SCORE + ply) : 0;
        }

        List<Move> orderedMoves = new ArrayList<>(moves);
        orderMoves(board, orderedMoves, ttMove, ply, ctx);

        boolean inCheck = ctx.useLMR && board.isKingAttacked();
        Move killer1 = (ctx.useKillers && ply < MAX_PLY) ? ctx.killers[ply][0] : null;
        Move killer2 = (ctx.useKillers && ply < MAX_PLY) ? ctx.killers[ply][1] : null;

        Move bestMove = orderedMoves.get(0);
        int bestScore = -INF;
        int moveCount = orderedMoves.size();

        for (int moveIndex = 0; moveIndex < moveCount; moveIndex++) {
            Move move = orderedMoves.get(moveIndex);
            boolean isCapOrPromo = isCaptureOrPromotion(board, move);
            boolean isKiller = move.equals(killer1) || move.equals(killer2);

            int score;
            board.doMove(move);
            try {
                int nextDepth = depth - 1;
                if (nextDepth == 0 && ply < 10 && board.isKingAttacked()) {
                    nextDepth = 1;
                }

                if (moveIndex == 0 || !ctx.usePVS) {
                    score = -negamax(board, nextDepth, ply + 1, -beta, -alpha, ctx);
                } else {
                    int reducedDepth = nextDepth;
                    if (ctx.useLMR && depth >= 3 && moveIndex >= 4 && !inCheck && !isCapOrPromo
                            && !isKiller && nextDepth > 1 && !board.isKingAttacked()) {
                        reducedDepth = nextDepth - 1;
                    }
                    score = -negamax(board, reducedDepth, ply + 1, -alpha - 1, -alpha, ctx);
                    if (score > alpha && reducedDepth < nextDepth) {
                        score = -negamax(board, nextDepth, ply + 1, -alpha - 1, -alpha, ctx);
                    }
                    if (score > alpha && score < beta) {
                        score = -negamax(board, nextDepth, ply + 1, -beta, -alpha, ctx);
                    }
                }
            } finally {
                board.undoMove();
            }

            if (score > bestScore) {
                bestScore = score;
                bestMove = move;
            }
            if (score > alpha) {
                alpha = score;
            }
            if (alpha >= beta) {
                if (!isCapOrPromo) {
                    if (ctx.useKillers && ply < MAX_PLY && !move.equals(ctx.killers[ply][0])) {
                        ctx.killers[ply][1] = ctx.killers[ply][0];
                        ctx.killers[ply][0] = move;
                    }
                    if (ctx.useHistory) {
                        int sideIdx = board.getSideToMove() == Side.WHITE ? 0 : 1;
                        int f = move.getFrom().ordinal();
                        int t = move.getTo().ordinal();
                        if (f < 64 && t < 64) {
                            int h = ctx.history[sideIdx][f][t] + depth * depth;
                            if (h > 600_000) {
                                for (int a = 0; a < 64; a++) {
                                    for (int b = 0; b < 64; b++) {
                                        ctx.history[sideIdx][a][b] >>= 1;
                                    }
                                }
                                h = ctx.history[sideIdx][f][t] + depth * depth;
                            }
                            ctx.history[sideIdx][f][t] = h;
                        }
                    }
                }
                break;
            }
        }

        if (ctx.useTT) {
            byte flag;
            if (bestScore <= alphaOrig) {
                flag = TT_UPPER;
            } else if (bestScore >= beta) {
                flag = TT_LOWER;
            } else {
                flag = TT_EXACT;
            }
            storeTT(board, depth, bestScore, flag, bestMove, ply, ctx);
        }

        return bestScore;
    }

    private static int quiescence(Board board, int alpha, int beta, int ply, int qDepth, SearchContext ctx) {
        ctx.checkTimeout();

        boolean inCheck = board.isKingAttacked();
        List<Move> legalMoves = null;
        if (inCheck) {
            legalMoves = board.legalMoves();
            if (legalMoves.isEmpty()) {
                return -MATE_SCORE + ply;
            }
        }

        int standPat = evaluate(board, ctx);
        if (!inCheck) {
            if (standPat >= beta) {
                return beta;
            }
            if (standPat > alpha) {
                alpha = standPat;
            }
        }

        if (qDepth <= 0) {
            return standPat;
        }

        if (legalMoves == null) {
            legalMoves = board.legalMoves();
        }

        int scratchIdx = Math.min(ply, SCRATCH_PLIES - 1);
        List<Move> candidates = ctx.qCandidates[scratchIdx];
        candidates.clear();

        if (inCheck && qDepth >= 1) {
            candidates.addAll(legalMoves);
        } else {
            for (int i = 0, n = legalMoves.size(); i < n; i++) {
                Move move = legalMoves.get(i);
                if (isCaptureOrPromotion(board, move)) {
                    candidates.add(move);
                }
            }
        }

        if (candidates.isEmpty()) {
            return inCheck ? standPat : alpha;
        }

        orderMoves(board, candidates, null, scratchIdx, ctx);

        for (int i = 0, n = candidates.size(); i < n; i++) {
            Move move = candidates.get(i);
            if (!inCheck && move.getPromotion() == Piece.NONE) {
                Piece captured = board.getPiece(move.getTo());
                int gain = captured != Piece.NONE ? getPieceValue(captured.getPieceType()) : 100;
                if (standPat + gain + 250 < alpha) {
                    continue;
                }
            }

            int score;
            board.doMove(move);
            try {
                score = -quiescence(board, -beta, -alpha, ply + 1, qDepth - 1, ctx);
            } finally {
                board.undoMove();
            }

            if (score >= beta) {
                return beta;
            }
            if (score > alpha) {
                alpha = score;
            }
        }

        return alpha;
    }

    private static Move probeTTMove(Board board, SearchContext ctx) {
        if (!ctx.useTT) {
            return null;
        }
        long key = board.getZobristKey();
        int idx = (int) (key & TT_MASK);
        TranspositionTable tt = ctx.tt;
        if (tt.keys[idx] == key && tt.evalProfiles[idx] == ctx.evalProfile) {
            return tt.bestMoves[idx];
        }
        return null;
    }

    private static void storeTT(Board board, int depth, int score, byte flag, Move bestMove, int ply, SearchContext ctx) {
        if (!ctx.useTT) {
            return;
        }
        long key = board.getZobristKey();
        int idx = (int) (key & TT_MASK);
        TranspositionTable tt = ctx.tt;
        if (tt.keys[idx] == key
                && tt.evalProfiles[idx] == ctx.evalProfile
                && tt.generations[idx] == tt.currentGen
                && tt.depths[idx] > depth
                && flag != TT_EXACT) {
            return;
        }
        tt.keys[idx] = key;
        tt.depths[idx] = (byte) Math.min(127, depth);
        tt.scores[idx] = scoreToTT(score, ply);
        tt.flags[idx] = flag;
        tt.generations[idx] = tt.currentGen;
        tt.evalProfiles[idx] = ctx.evalProfile;
        tt.bestMoves[idx] = bestMove;
    }

    private static int scoreToTT(int score, int ply) {
        if (score > MATE_THRESHOLD) {
            return score + ply;
        }
        if (score < -MATE_THRESHOLD) {
            return score - ply;
        }
        return score;
    }

    private static int scoreFromTT(int score, int ply) {
        if (score > MATE_THRESHOLD) {
            return score - ply;
        }
        if (score < -MATE_THRESHOLD) {
            return score + ply;
        }
        return score;
    }

    private static boolean isCaptureOrPromotion(Board board, Move move) {
        if (move.getPromotion() != Piece.NONE || board.getPiece(move.getTo()) != Piece.NONE) {
            return true;
        }
        Piece moving = board.getPiece(move.getFrom());
        return moving.getPieceType() == PieceType.PAWN && move.getFrom().getFile() != move.getTo().getFile();
    }

    private static void orderMoves(Board board, List<Move> moves, Move ttMove, int ply, SearchContext ctx) {
        int size = moves.size();
        if (size <= 1) {
            return;
        }
        int scratchIdx = Math.min(ply, SCRATCH_PLIES - 1);
        int[] scores = size <= 256 ? ctx.orderScores[scratchIdx] : new int[size];

        Move killer1 = (ctx.useKillers && ply < MAX_PLY) ? ctx.killers[ply][0] : null;
        Move killer2 = (ctx.useKillers && ply < MAX_PLY) ? ctx.killers[ply][1] : null;
        int sideIdx = board.getSideToMove() == Side.WHITE ? 0 : 1;

        for (int i = 0; i < size; i++) {
            Move move = moves.get(i);
            if (move.equals(ttMove)) {
                scores[i] = 2_000_000;
                continue;
            }

            int score = 0;
            if (move.getPromotion() != Piece.NONE) {
                score += 1_500_000 + getPieceValue(move.getPromotion().getPieceType());
            }

            Piece captured = board.getPiece(move.getTo());
            if (captured != Piece.NONE) {
                Piece attacker = board.getPiece(move.getFrom());
                score += 1_000_000 + 10 * getPieceValue(captured.getPieceType()) - getPieceValue(attacker.getPieceType());
            } else if (isCaptureOrPromotion(board, move)) {
                score += 1_000_900;
            } else if (move.equals(killer1)) {
                score += 800_000;
            } else if (move.equals(killer2)) {
                score += 700_000;
            } else if (ctx.useHistory) {
                int f = move.getFrom().ordinal();
                int t = move.getTo().ordinal();
                if (f < 64 && t < 64) {
                    score += ctx.history[sideIdx][f][t];
                }
            }

            scores[i] = score;
        }

        for (int i = 1; i < size; i++) {
            Move keyMove = moves.get(i);
            int keyScore = scores[i];
            int j = i - 1;
            while (j >= 0 && scores[j] < keyScore) {
                moves.set(j + 1, moves.get(j));
                scores[j + 1] = scores[j];
                j--;
            }
            moves.set(j + 1, keyMove);
            scores[j + 1] = keyScore;
        }
    }

    private static int evaluate(Board board, SearchContext ctx) {
        int mgWhite = 0;
        int egWhite = 0;
        int phase = 0;
        int whiteBishops = 0;
        int blackBishops = 0;

        for (int rank = 0; rank < 8; rank++) {
            for (int file = 0; file < 8; file++) {
                Piece piece = board.getPiece(SQUARES[rank * 8 + file]);
                if (piece == Piece.NONE) {
                    continue;
                }

                PieceType type = piece.getPieceType();
                boolean isWhite = piece.getPieceSide() == Side.WHITE;
                int pstRow = isWhite ? (7 - rank) : rank;
                int value = getPieceValue(type);

                phase += getPhaseWeight(type);
                if (type == PieceType.BISHOP) {
                    if (isWhite) {
                        whiteBishops++;
                    } else {
                        blackBishops++;
                    }
                }

                int mgPst = getMgPstValue(type, pstRow, file);
                int egPst = ctx.useEndgameEval ? getEgPstValue(type, pstRow, file) : mgPst;

                if (isWhite) {
                    mgWhite += value + mgPst;
                    egWhite += value + egPst;
                } else {
                    mgWhite -= value + mgPst;
                    egWhite -= value + egPst;
                }
            }
        }

        if (ctx.useEndgameEval) {
            if (whiteBishops >= 2) {
                mgWhite += 25;
                egWhite += 35;
            }
            if (blackBishops >= 2) {
                mgWhite -= 25;
                egWhite -= 35;
            }
        }

        if (board.getCastleRight(Side.WHITE) != CastleRight.NONE) {
            mgWhite += 18;
        }
        if (board.getCastleRight(Side.BLACK) != CastleRight.NONE) {
            mgWhite -= 18;
        }

        if (ctx.useKingSafety && phase > 6) {
            mgWhite += evaluateKingSafety(board, Side.WHITE);
            mgWhite -= evaluateKingSafety(board, Side.BLACK);
        }

        int whiteScore;
        if (ctx.useEndgameEval) {
            int clampedPhase = Math.min(24, phase);
            whiteScore = (mgWhite * clampedPhase + egWhite * (24 - clampedPhase)) / 24;
        } else {
            whiteScore = mgWhite;
        }

        return board.getSideToMove() == Side.WHITE ? whiteScore : -whiteScore;
    }

    private static int evaluateKingSafety(Board board, Side side) {
        Square kingSq = board.getKingSquare(side);
        if (kingSq == Square.NONE) {
            return 0;
        }

        int bonus = 0;
        int file = kingSq.getFile().ordinal();
        int rank = kingSq.getRank().ordinal();
        int homeRank = side == Side.WHITE ? 0 : 7;
        int shieldRank1 = side == Side.WHITE ? 1 : 6;
        int shieldRank2 = side == Side.WHITE ? 2 : 5;
        Piece ownPawn = side == Side.WHITE ? Piece.WHITE_PAWN : Piece.BLACK_PAWN;

        if (rank == homeRank && (file >= 6 || file <= 2)) {
            bonus += 30;
            int startF = file >= 5 ? 5 : 0;
            int endF = file >= 5 ? 7 : 2;
            for (int f = startF; f <= endF; f++) {
                if (board.getPiece(SQUARES[shieldRank1 * 8 + f]) == ownPawn) {
                    bonus += 12;
                } else if (board.getPiece(SQUARES[shieldRank2 * 8 + f]) == ownPawn) {
                    bonus += 6;
                }
            }
        } else if (board.getCastleRight(side) != CastleRight.NONE) {
            bonus += 10;
        } else if (rank == homeRank && file >= 3 && file <= 5) {
            bonus -= 28;
        }

        return bonus;
    }

    private static int getPhaseWeight(PieceType type) {
        return switch (type) {
            case KNIGHT, BISHOP -> 1;
            case ROOK -> 2;
            case QUEEN -> 4;
            default -> 0;
        };
    }

    private static int parseFullMoveNumber(String fen) {
        if (fen == null || fen.isBlank()) {
            return 1;
        }
        String[] parts = fen.trim().split("\\s+");
        if (parts.length >= 6) {
            try {
                return Math.max(1, Integer.parseInt(parts[5]));
            } catch (NumberFormatException ignored) {
            }
        }
        return 1;
    }

    private static int getPieceValue(PieceType type) {
        return switch (type) {
            case PAWN -> 100;
            case KNIGHT -> 320;
            case BISHOP -> 330;
            case ROOK -> 500;
            case QUEEN -> 900;
            default -> 0;
        };
    }

    private static int getMgPstValue(PieceType type, int row, int col) {
        return switch (type) {
            case PAWN -> PAWN_MG_PST[row][col];
            case KNIGHT -> KNIGHT_PST[row][col];
            case BISHOP -> BISHOP_PST[row][col];
            case ROOK -> ROOK_PST[row][col];
            case QUEEN -> QUEEN_PST[row][col];
            case KING -> KING_MG_PST[row][col];
            default -> 0;
        };
    }

    private static int getEgPstValue(PieceType type, int row, int col) {
        return switch (type) {
            case PAWN -> PAWN_EG_PST[row][col];
            case KING -> KING_EG_PST[row][col];
            default -> getMgPstValue(type, row, col);
        };
    }
}