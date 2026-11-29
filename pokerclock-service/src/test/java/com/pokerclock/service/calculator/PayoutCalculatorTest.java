package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.entity.PayoutTemplateItem;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.PayoutRowVO;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PayoutCalculatorTest {

    private final PayoutCalculator calculator = new PayoutCalculator();

    @Test
    void allocatesPrizePoolExactly() {
        List<PayoutTemplateItem> items = template(1L, 2, 10,
                item(1, "50"), item(2, "30"), item(3, "20"));

        PayoutProjectionVO projection = calculator.calculate(9, 10_001L, 1L, items);

        assertEquals(3, projection.getPaidPlaces());
        assertEquals(10_001L, sum(projection));
        assertEquals(5_001L, projection.getRows().get(0).getAmountCents());
        assertEquals(3_000L, projection.getRows().get(1).getAmountCents());
        assertEquals(2_000L, projection.getRows().get(2).getAmountCents());
    }

    @Test
    void choosesNarrowestMatchingPlayerRange() {
        List<PayoutTemplateItem> items = new ArrayList<PayoutTemplateItem>();
        items.addAll(template(1L, 2, 10, item(1, "50"), item(2, "50")));
        items.addAll(template(2L, 2, 4, item(1, "70"), item(2, "30")));

        PayoutProjectionVO projection = calculator.calculate(3, 10_000L, null, items);

        assertEquals(2, projection.getPaidPlaces());
        assertEquals(7_000L, projection.getRows().get(0).getAmountCents());
        assertEquals(3_000L, projection.getRows().get(1).getAmountCents());
        assertEquals(10_000L, sum(projection));
    }

    @Test
    void filtersByTemplateId() {
        List<PayoutTemplateItem> items = new ArrayList<PayoutTemplateItem>();
        items.addAll(template(1L, 2, 10, item(1, "50"), item(2, "50")));
        items.addAll(template(2L, 2, 10, item(1, "100")));

        PayoutProjectionVO projection = calculator.calculate(5, 9_999L, 2L, items);

        assertEquals(1, projection.getPaidPlaces());
        assertEquals(9_999L, projection.getRows().get(0).getAmountCents());
    }

    @Test
    void rejectsPercentageSumOtherThanOneHundred() {
        List<PayoutTemplateItem> items = template(1L, 2, 10,
                item(1, "60"), item(2, "30"));
        BizException error = assertThrows(BizException.class,
                () -> calculator.calculate(5, 10_000L, 1L, items));
        assertTrue(error.getMessage().contains("100%"));
    }

    @Test
    void returnsEmptyProjectionForSinglePlayerOrUnknownRange() {
        List<PayoutTemplateItem> items = template(1L, 5, 10, item(1, "100"));
        PayoutProjectionVO single = calculator.calculate(1, 10_000L, 1L, items);
        assertEquals(0, single.getPaidPlaces());
        assertTrue(single.getRows().isEmpty());

        PayoutProjectionVO unknown = calculator.calculate(4, 10_000L, 1L, items);
        assertEquals(0, unknown.getPaidPlaces());
        assertTrue(unknown.getRows().isEmpty());
    }

    private static long sum(PayoutProjectionVO projection) {
        long total = 0L;
        for (PayoutRowVO row : projection.getRows()) {
            total += row.getAmountCents();
        }
        return total;
    }

    private static List<PayoutTemplateItem> template(Long templateId, int min, int max,
                                                     PayoutTemplateItem... rows) {
        for (PayoutTemplateItem row : rows) {
            row.setTemplateId(templateId);
            row.setPlayerMin(min);
            row.setPlayerMax(max);
        }
        return Arrays.asList(rows);
    }

    private static PayoutTemplateItem item(int rank, String percentage) {
        PayoutTemplateItem item = new PayoutTemplateItem();
        item.setRankNo(rank);
        item.setPercentage(new BigDecimal(percentage));
        return item;
    }
}
