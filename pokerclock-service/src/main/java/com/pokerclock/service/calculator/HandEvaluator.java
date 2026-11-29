package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 德州扑克 5/7 张牌评估器。牌编码：rank * 4 + suit，rank=2..14，suit=0..3。
 * 返回值越大牌力越强。
 */
public final class HandEvaluator {

    public static final int CATEGORY_HIGH_CARD = 0;
    public static final int CATEGORY_PAIR = 1;
    public static final int CATEGORY_TWO_PAIR = 2;
    public static final int CATEGORY_TRIPS = 3;
    public static final int CATEGORY_STRAIGHT = 4;
    public static final int CATEGORY_FLUSH = 5;
    public static final int CATEGORY_FULL_HOUSE = 6;
    public static final int CATEGORY_QUADS = 7;
    public static final int CATEGORY_STRAIGHT_FLUSH = 8;

    private static final String RANKS = "23456789TJQKA";
    private static final String SUITS = "shdc";

    private HandEvaluator() {
    }

    public static int parseCard(String text) {
        if (text == null || text.trim().length() != 2) {
            throw BizException.badRequest("无效牌面: " + text);
        }
        String s = text.trim();
        int rankIdx = RANKS.indexOf(Character.toUpperCase(s.charAt(0)));
        int suitIdx = SUITS.indexOf(Character.toLowerCase(s.charAt(1)));
        if (rankIdx < 0 || suitIdx < 0) {
            throw BizException.badRequest("无效牌面: " + text);
        }
        return (rankIdx + 2) * 4 + suitIdx;
    }

    public static String cardToString(int card) {
        int rank = card / 4;
        int suit = card % 4;
        return String.valueOf(RANKS.charAt(rank - 2)) + SUITS.charAt(suit);
    }

    public static long evaluate7(int[] cards) {
        if (cards == null || cards.length != 7) {
            throw new IllegalArgumentException("evaluate7 requires exactly 7 cards");
        }
        long best = Long.MIN_VALUE;
        int[] hand = new int[5];
        for (int a = 0; a < 3; a++) {
            for (int b = a + 1; b < 4; b++) {
                for (int c = b + 1; c < 5; c++) {
                    for (int d = c + 1; d < 6; d++) {
                        for (int e = d + 1; e < 7; e++) {
                            hand[0] = cards[a];
                            hand[1] = cards[b];
                            hand[2] = cards[c];
                            hand[3] = cards[d];
                            hand[4] = cards[e];
                            long score = evaluate5(hand);
                            if (score > best) {
                                best = score;
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    public static long evaluate5(int[] cards) {
        if (cards == null || cards.length != 5) {
            throw new IllegalArgumentException("evaluate5 requires exactly 5 cards");
        }
        int[] ranks = new int[5];
        int[] suits = new int[5];
        for (int i = 0; i < 5; i++) {
            ranks[i] = cards[i] / 4;
            suits[i] = cards[i] % 4;
        }
        Arrays.sort(ranks);
        // descending
        for (int i = 0; i < 2; i++) {
            int tmp = ranks[i];
            ranks[i] = ranks[4 - i];
            ranks[4 - i] = tmp;
        }

        boolean flush = suits[0] == suits[1] && suits[1] == suits[2]
                && suits[2] == suits[3] && suits[3] == suits[4];
        int straightHigh = straightHigh(ranks);

        int[] counts = new int[15];
        for (int r : ranks) {
            counts[r]++;
        }
        List<int[]> groups = new ArrayList<int[]>();
        for (int r = 14; r >= 2; r--) {
            if (counts[r] > 0) {
                groups.add(new int[]{r, counts[r]});
            }
        }
        groups.sort(new Comparator<int[]>() {
            @Override
            public int compare(int[] a, int[] b) {
                if (a[1] != b[1]) {
                    return b[1] - a[1];
                }
                return b[0] - a[0];
            }
        });

        if (flush && straightHigh > 0) {
            return score(CATEGORY_STRAIGHT_FLUSH, straightHigh, 0, 0, 0, 0);
        }
        if (groups.get(0)[1] == 4) {
            int quad = groups.get(0)[0];
            int kicker = groups.get(1)[0];
            return score(CATEGORY_QUADS, quad, kicker, 0, 0, 0);
        }
        if (groups.get(0)[1] == 3 && groups.get(1)[1] == 2) {
            return score(CATEGORY_FULL_HOUSE, groups.get(0)[0], groups.get(1)[0], 0, 0, 0);
        }
        if (flush) {
            return score(CATEGORY_FLUSH, ranks[0], ranks[1], ranks[2], ranks[3], ranks[4]);
        }
        if (straightHigh > 0) {
            return score(CATEGORY_STRAIGHT, straightHigh, 0, 0, 0, 0);
        }
        if (groups.get(0)[1] == 3) {
            int trip = groups.get(0)[0];
            List<Integer> kickers = new ArrayList<Integer>();
            for (int[] g : groups) {
                if (g[0] != trip) {
                    kickers.add(g[0]);
                }
            }
            return score(CATEGORY_TRIPS, trip, kickers.get(0), kickers.get(1), 0, 0);
        }
        if (groups.get(0)[1] == 2 && groups.get(1)[1] == 2) {
            int highPair = Math.max(groups.get(0)[0], groups.get(1)[0]);
            int lowPair = Math.min(groups.get(0)[0], groups.get(1)[0]);
            int kicker = 0;
            for (int[] g : groups) {
                if (g[0] != highPair && g[0] != lowPair) {
                    kicker = g[0];
                }
            }
            return score(CATEGORY_TWO_PAIR, highPair, lowPair, kicker, 0, 0);
        }
        if (groups.get(0)[1] == 2) {
            int pair = groups.get(0)[0];
            List<Integer> kickers = new ArrayList<Integer>();
            for (int[] g : groups) {
                if (g[0] != pair) {
                    kickers.add(g[0]);
                }
            }
            return score(CATEGORY_PAIR, pair, kickers.get(0), kickers.get(1), kickers.get(2), 0);
        }
        return score(CATEGORY_HIGH_CARD, ranks[0], ranks[1], ranks[2], ranks[3], ranks[4]);
    }

    /** 返回顺子最高牌，无顺子返回 0；A2345 以 5 为高牌。 */
    private static int straightHigh(int[] sortedDesc) {
        boolean[] present = new boolean[15];
        for (int r : sortedDesc) {
            present[r] = true;
        }
        for (int high = 14; high >= 5; high--) {
            if (present[high] && present[high - 1] && present[high - 2]
                    && present[high - 3] && present[high - 4]) {
                return high;
            }
        }
        if (present[14] && present[5] && present[4] && present[3] && present[2]) {
            return 5;
        }
        return 0;
    }

    private static long score(int category, int a, int b, int c, int d, int e) {
        long v = category;
        v = v * 15 + a;
        v = v * 15 + b;
        v = v * 15 + c;
        v = v * 15 + d;
        v = v * 15 + e;
        return v;
    }
}
