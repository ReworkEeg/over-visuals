package dev.overvisuals.visual;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Правила шахмат и бот. Клетка = ряд * 8 + вертикаль (ряд 0 - первая горизонталь белых).
 * Фигуры: 1 пешка, 2 конь, 3 слон, 4 ладья, 5 ферзь, 6 король; белые положительные, чёрные отрицательные.
 * Ход кодируется числом: откуда | куда << 6 | превращение << 12.
 */
public final class ChessRules {
    public final int[] board = new int[64];
    /** 1 - ходят белые, -1 - чёрные. */
    public int side = 1;
    /** Рокировки: 1 - белые короткая, 2 - белые длинная, 4 - чёрные короткая, 8 - чёрные длинная. */
    public int castle = 15;
    /** Клетка для взятия на проходе или -1. */
    public int ep = -1;
    /** Полуходы без взятий и ходов пешками (правило 50 ходов). */
    public int quiet;

    public static int from(int m) { return m & 63; }

    public static int to(int m) { return (m >> 6) & 63; }

    public static int promo(int m) { return (m >> 12) & 7; }

    public static int move(int from, int to, int promo) { return from | to << 6 | promo << 12; }

    public ChessRules() {
        int[] back = {4, 2, 3, 5, 6, 3, 2, 4};
        for (int f = 0; f < 8; f++) {
            board[f] = back[f];
            board[8 + f] = 1;
            board[48 + f] = -1;
            board[56 + f] = -back[f];
        }
    }

    public ChessRules copy() {
        ChessRules c = new ChessRules();
        System.arraycopy(board, 0, c.board, 0, 64);
        c.side = side;
        c.castle = castle;
        c.ep = ep;
        c.quiet = quiet;
        return c;
    }

    // ================= ходы =================
    private static final int[] KNIGHT = {-17, -15, -10, -6, 6, 10, 15, 17};
    private static final int[] KING = {-9, -8, -7, -1, 1, 7, 8, 9};
    private static final int[] DIAG = {-9, -7, 7, 9}, LINE = {-8, -1, 1, 8};

    private static boolean onBoard(int from, int to, int step) {
        if (to < 0 || to > 63) return false;
        int df = Math.abs((to & 7) - (from & 7));
        // шаг не должен перескакивать через край доски
        return switch (Math.abs(step)) {
            case 1, 7, 9 -> df == 1;
            case 8 -> df == 0;
            case 6, 10 -> df == 2;
            case 15, 17 -> df == 1;
            default -> true;
        };
    }

    /** Бьёт ли сторона by клетку sq. */
    public boolean attacked(int sq, int by) {
        int pawnFrom1 = sq - 8 * by - 1, pawnFrom2 = sq - 8 * by + 1;
        if (pawnFrom1 >= 0 && pawnFrom1 < 64 && Math.abs((pawnFrom1 & 7) - (sq & 7)) == 1 && board[pawnFrom1] == by) return true;
        if (pawnFrom2 >= 0 && pawnFrom2 < 64 && Math.abs((pawnFrom2 & 7) - (sq & 7)) == 1 && board[pawnFrom2] == by) return true;
        for (int st : KNIGHT) {
            int t = sq + st;
            if (onBoard(sq, t, st) && board[t] == 2 * by) return true;
        }
        for (int st : KING) {
            int t = sq + st;
            if (onBoard(sq, t, st) && board[t] == 6 * by) return true;
        }
        for (int st : DIAG) {
            int p = sq;
            while (true) {
                int t = p + st;
                if (!onBoard(p, t, st)) break;
                if (board[t] != 0) {
                    if (board[t] == 3 * by || board[t] == 5 * by) return true;
                    break;
                }
                p = t;
            }
        }
        for (int st : LINE) {
            int p = sq;
            while (true) {
                int t = p + st;
                if (!onBoard(p, t, st)) break;
                if (board[t] != 0) {
                    if (board[t] == 4 * by || board[t] == 5 * by) return true;
                    break;
                }
                p = t;
            }
        }
        return false;
    }

    public int king(int color) {
        for (int i = 0; i < 64; i++) if (board[i] == 6 * color) return i;
        return -1;
    }

    public boolean inCheck(int color) {
        int k = king(color);
        return k >= 0 && attacked(k, -color);
    }

    private void pseudo(List<Integer> out) {
        for (int sq = 0; sq < 64; sq++) {
            int p = board[sq];
            if (p == 0 || Integer.signum(p) != side) continue;
            switch (Math.abs(p)) {
                case 1 -> {
                    int fwd = sq + 8 * side, rank = sq >> 3, last = side > 0 ? 7 : 0, start = side > 0 ? 1 : 6;
                    if (fwd >= 0 && fwd < 64 && board[fwd] == 0) {
                        addPawn(out, sq, fwd, last);
                        int two = fwd + 8 * side;
                        if (rank == start && board[two] == 0) out.add(move(sq, two, 0));
                    }
                    for (int df : new int[]{-1, 1}) {
                        int t = fwd + df;
                        if (fwd < 0 || fwd > 63 || t < 0 || t > 63 || (t >> 3) != (fwd >> 3)) continue;
                        if (board[t] != 0 && Integer.signum(board[t]) == -side || t == ep) addPawn(out, sq, t, last);
                    }
                }
                case 2 -> jumps(out, sq, KNIGHT);
                case 3 -> slides(out, sq, DIAG);
                case 4 -> slides(out, sq, LINE);
                case 5 -> {
                    slides(out, sq, DIAG);
                    slides(out, sq, LINE);
                }
                default -> {
                    jumps(out, sq, KING);
                    int home = side > 0 ? 4 : 60;
                    if (sq == home && !attacked(home, -side)) {
                        int kBit = side > 0 ? 1 : 4, qBit = side > 0 ? 2 : 8;
                        if ((castle & kBit) != 0 && board[home + 1] == 0 && board[home + 2] == 0 && board[home + 3] == 4 * side
                                && !attacked(home + 1, -side) && !attacked(home + 2, -side)) out.add(move(home, home + 2, 0));
                        if ((castle & qBit) != 0 && board[home - 1] == 0 && board[home - 2] == 0 && board[home - 3] == 0
                                && board[home - 4] == 4 * side && !attacked(home - 1, -side) && !attacked(home - 2, -side)) {
                            out.add(move(home, home - 2, 0));
                        }
                    }
                }
            }
        }
    }

    private void addPawn(List<Integer> out, int from, int to, int last) {
        if ((to >> 3) == last) for (int pr : new int[]{5, 2, 4, 3}) out.add(move(from, to, pr));
        else out.add(move(from, to, 0));
    }

    private void jumps(List<Integer> out, int sq, int[] steps) {
        for (int st : steps) {
            int t = sq + st;
            if (onBoard(sq, t, st) && (board[t] == 0 || Integer.signum(board[t]) == -side)) out.add(move(sq, t, 0));
        }
    }

    private void slides(List<Integer> out, int sq, int[] steps) {
        for (int st : steps) {
            int p = sq;
            while (true) {
                int t = p + st;
                if (!onBoard(p, t, st)) break;
                if (board[t] == 0) out.add(move(sq, t, 0));
                else {
                    if (Integer.signum(board[t]) == -side) out.add(move(sq, t, 0));
                    break;
                }
                p = t;
            }
        }
    }

    /** Все разрешённые ходы стороны, которая ходит. */
    public List<Integer> legal() {
        List<Integer> ps = new ArrayList<>(48), out = new ArrayList<>(48);
        pseudo(ps);
        for (int m : ps) {
            ChessRules c = copy();
            c.apply(m);
            if (!c.inCheck(side)) out.add(m);
        }
        return out;
    }

    /** Делает ход без проверки (проверка - через legal()). Возвращает взятую фигуру. */
    public int apply(int m) {
        int f = from(m), t = to(m), p = board[f], captured = board[t];
        board[t] = p;
        board[f] = 0;
        if (Math.abs(p) == 1 && t == ep) { // взятие на проходе
            captured = board[t - 8 * side];
            board[t - 8 * side] = 0;
        }
        if (promo(m) != 0) board[t] = promo(m) * side;
        if (Math.abs(p) == 6 && Math.abs(t - f) == 2) { // рокировка: ладья перепрыгивает
            if (t > f) {
                board[t - 1] = board[t + 1];
                board[t + 1] = 0;
            } else {
                board[t + 1] = board[t - 2];
                board[t - 2] = 0;
            }
        }
        ep = Math.abs(p) == 1 && Math.abs(t - f) == 16 ? (f + t) / 2 : -1;
        if (Math.abs(p) == 6) castle &= side > 0 ? ~3 : ~12;
        for (int sq : new int[]{f, t}) {
            if (sq == 0) castle &= ~2;
            if (sq == 7) castle &= ~1;
            if (sq == 56) castle &= ~8;
            if (sq == 63) castle &= ~4;
        }
        quiet = Math.abs(p) == 1 || captured != 0 ? 0 : quiet + 1;
        side = -side;
        return captured;
    }

    /** Итог партии: 0 - продолжается, 1 - мат, 2 - пат, 3 - ничья (50 ходов или мало фигур). */
    public int result() {
        if (legal().isEmpty()) return inCheck(side) ? 1 : 2;
        if (quiet >= 100) return 3;
        int minors = 0;
        for (int p : board) {
            int a = Math.abs(p);
            if (a == 1 || a == 4 || a == 5) return 0;
            if (a == 2 || a == 3) minors++;
        }
        return minors <= 1 ? 3 : 0;
    }

    // ================= запись ходов =================
    public static String name(int m) {
        String s = "" + (char) ('a' + (from(m) & 7)) + (char) ('1' + (from(m) >> 3)) + (char) ('a' + (to(m) & 7)) + (char) ('1' + (to(m) >> 3));
        return promo(m) == 0 ? s : s + "  nbrq".charAt(promo(m));
    }

    /** Находит разрешённый ход по записи вроде "e2e4" или "e7e8q"; -1, если такого нет. */
    public int parse(String s) {
        for (int m : legal()) if (name(m).equalsIgnoreCase(s.trim())) return m;
        return -1;
    }

    // ================= бот =================
    private static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};
    /** Бонус за центр для коня и слона, за продвижение для пешки. */
    private static final int[] CENTER = {
            0, 1, 2, 3, 3, 2, 1, 0,
            1, 2, 3, 4, 4, 3, 2, 1,
            2, 3, 5, 6, 6, 5, 3, 2,
            3, 4, 6, 8, 8, 6, 4, 3,
            3, 4, 6, 8, 8, 6, 4, 3,
            2, 3, 5, 6, 6, 5, 3, 2,
            1, 2, 3, 4, 4, 3, 2, 1,
            0, 1, 2, 3, 3, 2, 1, 0};

    /** Оценка с точки зрения стороны, которая ходит. */
    private int eval() {
        int score = 0;
        for (int sq = 0; sq < 64; sq++) {
            int p = board[sq];
            if (p == 0) continue;
            int a = Math.abs(p), c = Integer.signum(p), rank = c > 0 ? sq >> 3 : 7 - (sq >> 3);
            int v = VALUE[a];
            switch (a) {
                case 1 -> v += rank * rank * 2 + ((sq & 7) == 3 || (sq & 7) == 4 ? rank * 3 : 0);
                case 2, 3 -> v += CENTER[sq] * 4;
                case 5 -> v += CENTER[sq];
                case 6 -> v += rank == 0 ? 10 : -rank * 8; // король в начале прячется
                default -> {
                }
            }
            score += v * c;
        }
        return score * side;
    }

    private int quiesce(int alpha, int beta, int depth) {
        int stand = eval();
        if (stand >= beta || depth == 0) return stand;
        alpha = Math.max(alpha, stand);
        for (int m : ordered()) {
            if (board[to(m)] == 0 && promo(m) == 0) continue;
            ChessRules c = copy();
            c.apply(m);
            if (c.inCheck(side)) continue;
            int s = -c.quiesce(-beta, -alpha, depth - 1);
            if (s >= beta) return s;
            alpha = Math.max(alpha, s);
        }
        return alpha;
    }

    /** Сначала взятия ценных фигур дешёвыми. */
    private List<Integer> ordered() {
        List<Integer> ms = new ArrayList<>(48);
        pseudo(ms);
        ms.sort((x, y) -> Integer.compare(score(y), score(x)));
        return ms;
    }

    private int score(int m) {
        int cap = board[to(m)];
        return (cap == 0 ? 0 : VALUE[Math.abs(cap)] * 10 - VALUE[Math.abs(board[from(m)])]) + promo(m) * 100;
    }

    private int search(int depth, int alpha, int beta, int ply) {
        if (depth == 0) return quiesce(alpha, beta, 4);
        boolean any = false;
        for (int m : ordered()) {
            ChessRules c = copy();
            c.apply(m);
            if (c.inCheck(side)) continue;
            any = true;
            int s = -c.search(depth - 1, -beta, -alpha, ply + 1);
            if (s >= beta) return s;
            alpha = Math.max(alpha, s);
        }
        if (!any) return inCheck(side) ? -100000 + ply : 0;
        return alpha;
    }

    /** Лучший ход для стороны, которая ходит. level: 0 - лёгкий, 1 - средний, 2 - сложный. */
    public int best(int level, Random rnd) {
        List<Integer> moves = legal();
        if (moves.isEmpty()) return -1;
        int depth = level == 0 ? 1 : level == 1 ? 2 : 4;
        int noise = level == 0 ? 120 : level == 1 ? 25 : 0;
        moves.sort((x, y) -> Integer.compare(score(y), score(x)));
        int bestMove = moves.get(0), bestScore = Integer.MIN_VALUE;
        for (int m : moves) {
            ChessRules c = copy();
            c.apply(m);
            int s = -c.search(depth - 1, -1_000_000, 1_000_000, 1) + (noise > 0 ? rnd.nextInt(noise * 2 + 1) - noise : 0);
            if (s > bestScore) {
                bestScore = s;
                bestMove = m;
            }
        }
        return bestMove;
    }
}
