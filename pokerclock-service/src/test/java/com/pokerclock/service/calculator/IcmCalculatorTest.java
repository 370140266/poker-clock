package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.IcmRequest;
import com.pokerclock.model.vo.IcmResultVO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IcmCalculatorTest {

    private final IcmCalculator calculator = new IcmCalculator();

    @Test
    void equalStacksSplitEqually() {
        IcmRequest request = request(
                Arrays.asList("A", "B", "C"),
                Arrays.asList(1_000L, 1_000L, 1_000L),
                Arrays.asList(10_000L, 5_000L));

        IcmResultVO result = calculator.calculate(request);

        assertEquals(15_000L, result.getTotalPrizeCents());
        assertEquals(3, result.getRows().size());
        long total = 0L;
        for (IcmResultVO.Row row : result.getRows()) {
            assertEquals(5_000L, row.getIcmCents());
            total += row.getIcmCents();
        }
        assertEquals(15_000L, total);
    }

    @Test
    void headsUpFollowsMalmuthHarville() {
        IcmRequest request = request(
                Arrays.asList("Big", "Small"),
                Arrays.asList(3_000L, 1_000L),
                Arrays.asList(10_000L, 4_000L));

        IcmResultVO result = calculator.calculate(request);

        assertEquals(2, result.getRows().size());
        IcmResultVO.Row first = byName(result, "Big");
        IcmResultVO.Row second = byName(result, "Small");
        assertEquals(8_500L, first.getIcmCents());
        assertEquals(5_500L, second.getIcmCents());
        assertEquals(10_500L, first.getChipChopCents());
        assertEquals(3_500L, second.getChipChopCents());
        assertEquals(14_000L, first.getIcmCents() + second.getIcmCents());
        assertEquals(14_000L, first.getChipChopCents() + second.getChipChopCents());
    }

    @Test
    void chipChopAndIcmAlwaysConservePrizePool() {
        IcmRequest request = request(
                Arrays.asList("A", "B", "C", "D"),
                Arrays.asList(5_000L, 3_000L, 2_000L, 1_000L),
                Arrays.asList(8_000L, 4_000L, 2_000L));

        IcmResultVO result = calculator.calculate(request);

        long icmTotal = 0L;
        long chopTotal = 0L;
        for (IcmResultVO.Row row : result.getRows()) {
            icmTotal += row.getIcmCents();
            chopTotal += row.getChipChopCents();
            assertTrue(row.getIcmCents() >= 0L);
        }
        assertEquals(14_000L, icmTotal);
        assertEquals(14_000L, chopTotal);
    }

    @Test
    void rowsAreSortedByIcmDescending() {
        IcmRequest request = request(
                Arrays.asList("Short", "Big", "Medium"),
                Arrays.asList(500L, 5_000L, 2_000L),
                Arrays.asList(9_000L, 4_000L, 2_000L));
        IcmResultVO result = calculator.calculate(request);
        long previous = Long.MAX_VALUE;
        for (IcmResultVO.Row row : result.getRows()) {
            assertTrue(row.getIcmCents() <= previous);
            previous = row.getIcmCents();
        }
        assertEquals("Big", result.getRows().get(0).getName());
    }

    @Test
    void rejectsInvalidInputs() {
        assertThrows(BizException.class, () -> calculator.calculate(null));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                Collections.singletonList("Solo"), Collections.singletonList(100L),
                Collections.singletonList(1_000L))));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                Arrays.asList("A", "B"), Arrays.asList(100L, 0L),
                Arrays.asList(1_000L, 500L))));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                Arrays.asList("A", "B"), Arrays.asList(100L, 100L),
                Collections.<Long>emptyList())));
    }

    private static IcmRequest request(java.util.List<String> names, java.util.List<Long> stacks,
                                      java.util.List<Long> payouts) {
        IcmRequest request = new IcmRequest();
        request.setNames(names);
        request.setStacks(stacks);
        request.setPayouts(payouts);
        return request;
    }

    private static IcmResultVO.Row byName(IcmResultVO result, String name) {
        for (IcmResultVO.Row row : result.getRows()) {
            if (name.equals(row.getName())) {
                return row;
            }
        }
        throw new AssertionError("missing row " + name);
    }
}
