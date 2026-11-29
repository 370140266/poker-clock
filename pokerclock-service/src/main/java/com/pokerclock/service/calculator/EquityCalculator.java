package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.OddsRequest;
import com.pokerclock.model.vo.OddsResultVO;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 德州扑克胜率/权益 Monte Carlo 估算器。支持 2-10 名玩家，未知底牌/公共牌随机发。
 */
public class EquityCalculator {

    private static final int MIN_ITERATIONS = 1000;
    private static final int MAX_ITERATIONS = 50000;
    private static final long TIME_LIMIT_NANOS = 3_000_000_000L;

    public OddsResultVO calculate(OddsRequest request) {
        return calculate(request, new Random().nextLong());
    }

    public OddsResultVO calculate(OddsRequest request, long seed) {
        if (request == null) {
            throw BizException.badRequest("请求不能为空");
        }
        List<List<String>> villainCards = request.getVillains() == null
                ? new ArrayList<List<String>>() : request.getVillains();
        int playerCount = 1 + villainCards.size();
        if (playerCount < 2 || playerCount > 10) {
            throw BizException.badRequest("玩家人数需在 2-10 人之间");
        }

        List<Integer> known = new ArrayList<Integer>();
        int[][] fixedHands = new int[playerCount][2];
        for (int i = 0; i < playerCount; i++) {
            List<String> cards = i == 0 ? request.getHero() : villainCards.get(i - 1);
            if (cards != null && cards.size() > 2) {
                throw BizException.badRequest("每位玩家最多 2 张底牌");
            }
            for (int j = 0; j < 2; j++) {
                fixedHands[i][j] = -1;
            }
            if (cards != null) {
                for (int j = 0; j < cards.size(); j++) {
                    int card = HandEvaluator.parseCard(cards.get(j));
                    if (known.contains(card)) {
                        throw BizException.badRequest("牌面重复: " + cards.get(j));
                    }
                    known.add(card);
                    fixedHands[i][j] = card;
                }
            }
        }

        List<String> boardText = request.getBoard() == null ? new ArrayList<String>() : request.getBoard();
        if (boardText.size() > 5) {
            throw BizException.badRequest("公共牌最多 5 张");
        }
        int[] fixedBoard = new int[5];
        for (int i = 0; i < 5; i++) {
            fixedBoard[i] = -1;
        }
        for (int i = 0; i < boardText.size(); i++) {
            int card = HandEvaluator.parseCard(boardText.get(i));
            if (known.contains(card)) {
                throw BizException.badRequest("牌面重复: " + boardText.get(i));
            }
            known.add(card);
            fixedBoard[i] = card;
        }

        List<String> deadText = request.getDead() == null ? new ArrayList<String>() : request.getDead();
        for (String text : deadText) {
            int card = HandEvaluator.parseCard(text);
            if (known.contains(card)) {
                throw BizException.badRequest("牌面重复: " + text);
            }
            known.add(card);
        }

        int requested = request.getIterations() == null ? 10000 : request.getIterations();
        int iterations = Math.max(MIN_ITERATIONS, Math.min(MAX_ITERATIONS, requested));

        int[] deck = new int[52 - known.size()];
        int ptr = 0;
        // HandEvaluator 的牌编码为 rank * 4 + suit（rank 2..14），不能直接遍历 0..51
        for (int rank = 2; rank <= 14; rank++) {
            for (int suit = 0; suit < 4; suit++) {
                int card = rank * 4 + suit;
                if (!known.contains(card)) {
                    deck[ptr++] = card;
                }
            }
        }

        double[] wins = new double[playerCount];
        double[] ties = new double[playerCount];
        double[] equity = new double[playerCount];
        int[] hands = new int[playerCount * 2];
        int[] board = new int[5];
        int[] seven = new int[7];
        long[] scores = new long[playerCount];
        Random random = new Random(seed);
        long start = System.nanoTime();
        int actual = 0;

        for (int it = 0; it < iterations; it++) {
            if ((it & 127) == 0 && System.nanoTime() - start > TIME_LIMIT_NANOS) {
                break;
            }
            for (int i = deck.length - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                int tmp = deck[i];
                deck[i] = deck[j];
                deck[j] = tmp;
            }
            int draw = 0;
            for (int p = 0; p < playerCount; p++) {
                for (int c = 0; c < 2; c++) {
                    int card = fixedHands[p][c];
                    if (card < 0) {
                        card = deck[draw++];
                    }
                    hands[p * 2 + c] = card;
                }
            }
            for (int i = 0; i < 5; i++) {
                int card = fixedBoard[i];
                if (card < 0) {
                    card = deck[draw++];
                }
                board[i] = card;
            }

            long best = Long.MIN_VALUE;
            int bestCount = 0;
            for (int p = 0; p < playerCount; p++) {
                seven[0] = hands[p * 2];
                seven[1] = hands[p * 2 + 1];
                System.arraycopy(board, 0, seven, 2, 5);
                long score = HandEvaluator.evaluate7(seven);
                scores[p] = score;
                if (score > best) {
                    best = score;
                    bestCount = 1;
                } else if (score == best) {
                    bestCount++;
                }
            }
            for (int p = 0; p < playerCount; p++) {
                if (scores[p] == best) {
                    if (bestCount == 1) {
                        wins[p] += 1D;
                    } else {
                        ties[p] += 1D;
                    }
                    equity[p] += 1D / bestCount;
                }
            }
            actual++;
        }

        long elapsed = (System.nanoTime() - start) / 1_000_000L;
        OddsResultVO result = new OddsResultVO();
        result.setIterations(actual);
        result.setElapsedMs(elapsed);
        result.setApproximate(Boolean.TRUE);
        List<String> names = request.getNames();
        for (int p = 0; p < playerCount; p++) {
            OddsResultVO.PlayerEquity pe = new OddsResultVO.PlayerEquity();
            String name = names != null && names.size() > p && names.get(p) != null
                    && !names.get(p).trim().isEmpty() ? names.get(p).trim() : (p == 0 ? "Hero" : "对手" + p);
            pe.setName(name);
            List<String> cards = new ArrayList<String>();
            List<String> raw = p == 0 ? request.getHero() : villainCards.get(p - 1);
            if (raw != null) {
                cards.addAll(raw);
            }
            pe.setCards(cards);
            double denominator = actual == 0 ? 1D : actual;
            pe.setWinPct(round(wins[p] * 100D / denominator));
            pe.setTiePct(round(ties[p] * 100D / denominator));
            pe.setEquityPct(round(equity[p] * 100D / denominator));
            result.getPlayers().add(pe);
        }
        return result;
    }

    private static double round(double value) {
        return Math.round(value * 100D) / 100D;
    }
}
