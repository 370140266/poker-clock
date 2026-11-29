package com.pokerclock.common.money;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeightedAllocatorTest {

    @Test
    void allocatesEveryCentExactly() {
        long[] amounts = WeightedAllocator.allocate(100L, new double[]{50, 30, 20});
        assertArrayEquals(new long[]{50L, 30L, 20L}, amounts);
    }

    @Test
    void distributesRoundingRemainderToLargestFraction() {
        long[] amounts = WeightedAllocator.allocate(100L, new double[]{1, 1, 1});
        assertArrayEquals(new long[]{34L, 33L, 33L}, amounts);
        assertEquals(100L, sum(amounts));
    }

    @Test
    void zeroTotalProducesZeros() {
        long[] amounts = WeightedAllocator.allocate(0L, new double[]{2, 1});
        assertArrayEquals(new long[]{0L, 0L}, amounts);
    }

    @Test
    void allZeroWeightsFallBackToEqualSplit() {
        long[] amounts = WeightedAllocator.allocate(10L, new double[]{0, 0, 0, 0});
        assertEquals(10L, sum(amounts));
        assertEquals(3L, amounts[0]);
        assertEquals(3L, amounts[1]);
        assertEquals(2L, amounts[2]);
        assertEquals(2L, amounts[3]);
    }

    @Test
    void randomAllocationsAlwaysConserveTotal() {
        Random random = new Random(20261129L);
        for (int round = 0; round < 500; round++) {
            int n = 1 + random.nextInt(20);
            long total = random.nextInt(100_000_000);
            double[] weights = new double[n];
            for (int i = 0; i < n; i++) {
                weights[i] = random.nextInt(10_000);
            }
            long[] amounts = WeightedAllocator.allocate(total, weights);
            assertEquals(total, sum(amounts), "round " + round);
            for (long amount : amounts) {
                assertTrue(amount >= 0L);
            }
        }
    }

    @Test
    void rejectsNegativeInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> WeightedAllocator.allocate(-1L, new double[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> WeightedAllocator.allocate(10L, new double[]{1, -1}));
    }

    private static long sum(long[] values) {
        long total = 0L;
        for (long value : values) {
            total += value;
        }
        return total;
    }
}
