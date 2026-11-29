package com.pokerclock.service.calculator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandEvaluatorTest {

    @Test
    void parsesAndRendersCards() {
        int aceSpades = HandEvaluator.parseCard("As");
        assertEquals(aceSpades, HandEvaluator.parseCard("AS"));
        assertEquals("As", HandEvaluator.cardToString(aceSpades));
        assertEquals(HandEvaluator.parseCard("Td"), HandEvaluator.parseCard("td"));
        assertThrows(RuntimeException.class, () -> HandEvaluator.parseCard("1x"));
        assertThrows(RuntimeException.class, () -> HandEvaluator.parseCard("A"));
    }

    @Test
    void detectsEveryCategory() {
        assertCategory("As Ks Qs Js Ts", HandEvaluator.CATEGORY_STRAIGHT_FLUSH);
        assertCategory("9h 9d 9c 9s 2d", HandEvaluator.CATEGORY_QUADS);
        assertCategory("Kh Kd Kc 7s 7d", HandEvaluator.CATEGORY_FULL_HOUSE);
        assertCategory("Ah Jh 8h 4h 2h", HandEvaluator.CATEGORY_FLUSH);
        assertCategory("9s 8d 7c 6h 5d", HandEvaluator.CATEGORY_STRAIGHT);
        assertCategory("Qh Qd Qc 7s 2d", HandEvaluator.CATEGORY_TRIPS);
        assertCategory("Jh Jd 4c 4s 9d", HandEvaluator.CATEGORY_TWO_PAIR);
        assertCategory("Th Td 8c 5s 2d", HandEvaluator.CATEGORY_PAIR);
        assertCategory("Ah Jd 8c 5s 3d", HandEvaluator.CATEGORY_HIGH_CARD);
    }

    @Test
    void wheelStraightIsFiveHigh() {
        long wheel = HandEvaluator.evaluate5(cards("As 2d 3c 4h 5s"));
        long sixHigh = HandEvaluator.evaluate5(cards("2s 3d 4c 5h 6s"));
        assertEquals(HandEvaluator.CATEGORY_STRAIGHT, categoryOf(wheel));
        assertTrue(sixHigh > wheel);
    }

    @Test
    void categoriesOutrankEachOther() {
        long highCard = HandEvaluator.evaluate5(cards("Ah Jd 8c 5s 3d"));
        long pair = HandEvaluator.evaluate5(cards("Th Td 8c 5s 2d"));
        long twoPair = HandEvaluator.evaluate5(cards("Jh Jd 4c 4s 9d"));
        long trips = HandEvaluator.evaluate5(cards("Qh Qd Qc 7s 2d"));
        long straight = HandEvaluator.evaluate5(cards("9s 8d 7c 6h 5d"));
        long flush = HandEvaluator.evaluate5(cards("Ah Jh 8h 4h 2h"));
        long fullHouse = HandEvaluator.evaluate5(cards("Kh Kd Kc 7s 7d"));
        long quads = HandEvaluator.evaluate5(cards("9h 9d 9c 9s 2d"));
        long straightFlush = HandEvaluator.evaluate5(cards("As Ks Qs Js Ts"));

        assertTrue(pair > highCard);
        assertTrue(twoPair > pair);
        assertTrue(trips > twoPair);
        assertTrue(straight > trips);
        assertTrue(flush > straight);
        assertTrue(fullHouse > flush);
        assertTrue(quads > fullHouse);
        assertTrue(straightFlush > quads);
    }

    @Test
    void kickersBreakTies() {
        long aceKing = HandEvaluator.evaluate5(cards("Ah Ad Kc 7s 2d"));
        long aceQueen = HandEvaluator.evaluate5(cards("Ah Ad Qc 7s 2d"));
        assertTrue(aceKing > aceQueen);

        long twoPairAceKicker = HandEvaluator.evaluate5(cards("Jh Jd 4c 4s Ad"));
        long twoPairKingKicker = HandEvaluator.evaluate5(cards("Jh Jd 4c 4s Kd"));
        assertTrue(twoPairAceKicker > twoPairKingKicker);
    }

    @Test
    void identicalRanksDifferentSuitsTie() {
        long first = HandEvaluator.evaluate5(cards("Ah Kd 9c 5s 3d"));
        long second = HandEvaluator.evaluate5(cards("As Kh 9d 5c 3c"));
        assertEquals(first, second);
    }

    @Test
    void evaluate7PicksBestFive() {
        // 两对 + 顺子听牌中的实际顺子
        long straight = HandEvaluator.evaluate7(cards("9s 8d 7c 6h 5d Kc 2s"));
        assertEquals(HandEvaluator.evaluate5(cards("9s 8d 7c 6h 5d")), straight);

        // 同花顺优先于四条
        long straightFlush = HandEvaluator.evaluate7(cards("As Ks Qs Js Ts 9h 9d"));
        assertEquals(HandEvaluator.evaluate5(cards("As Ks Qs Js Ts")), straightFlush);

        // 葫芦由两副三条组成
        long fullHouse = HandEvaluator.evaluate7(cards("Kh Kd Kc 7s 7d 7h 2c"));
        assertEquals(HandEvaluator.evaluate5(cards("Kh Kd Kc 7s 7d")), fullHouse);
    }

    @Test
    void invalidCardCountsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> HandEvaluator.evaluate5(new int[4]));
        assertThrows(IllegalArgumentException.class, () -> HandEvaluator.evaluate7(new int[5]));
    }

    private static void assertCategory(String hand, int category) {
        long score = HandEvaluator.evaluate5(cards(hand));
        int actual = categoryOf(score);
        assertEquals(category, actual, hand);
    }

    private static int categoryOf(long score) {
        long divisor = 1L;
        for (int i = 0; i < 5; i++) {
            divisor *= 15L;
        }
        return (int) (score / divisor);
    }

    static int[] cards(String text) {
        String[] parts = text.trim().split("\\s+");
        int[] cards = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            cards[i] = HandEvaluator.parseCard(parts[i]);
        }
        return cards;
    }
}
