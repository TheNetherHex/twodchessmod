package io.github.hex00.twodchessmod.chess;

import com.github.bhlangonijr.chesslib.Board;
import com.github.bhlangonijr.chesslib.Piece;
import com.github.bhlangonijr.chesslib.PieceType;
import com.github.bhlangonijr.chesslib.Square;
import com.github.bhlangonijr.chesslib.move.Move;

import java.util.Locale;

public final class ChessNotationHelper {
    private ChessNotationHelper() {
    }

    public static boolean isCaptureMove(Board board, Square from, Square to) {
        if (board.getPiece(to) != Piece.NONE) {
            return true;
        }
        Piece moving = board.getPiece(from);
        return moving.getPieceType() == PieceType.PAWN && from.getFile() != to.getFile();
    }

    public static String formatMoveNotation(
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

    public static String formatSanBase(Board boardBefore, Move move, boolean isCapture) {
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

    public static String formatSan(Board boardBefore, Move move, boolean isCapture, boolean check, boolean mate) {
        return formatSanBase(boardBefore, move, isCapture) + (mate ? "#" : (check ? "+" : ""));
    }

    public static Piece getPromotionPiece(com.github.bhlangonijr.chesslib.Side side, PieceType type) {
        if (side == com.github.bhlangonijr.chesslib.Side.WHITE) {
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
}