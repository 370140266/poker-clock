package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.OddsRequest;
import com.pokerclock.model.vo.OddsResultVO;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EquityCalculatorTest {

    private final EquityCalculator calculator = new EquityCalculator();

    @Test
    void acesAreFavoriteAndEquitiesSumToHundred() {
        OddsRequest request = new OddsRequest();
        request.setNames(Arrays.asList("Hero", "Villain 1", "Villain 2"));
        request.setHero(Arrays.asList("As", "Ah"));
        request.setVillains(Arrays.asList(
                Arrays.asList("Ks", "Kh"),
                Arrays.asList("Qs", "Qh")));
        request.setIterations(4_000);

        OddsResultVO result = calculator.calculate(request, 20261129L);

        assertEquals(3, result.getPlayers().size());
        assertEquals(Integer.valueOf(4_000), result.getIterations());
        double equitySum = 0D;
        for (OddsResultVO.PlayerEquity player : result.getPlayers()) {
            equitySum += player.getEquityPct();
        }
        assertEquals(100D, equitySum, 0.3D);
        OddsResultVO.PlayerEquity hero = result.getPlayers().get(0);
        assertEquals("Hero", hero.getName());
        assertEquals(Arrays.asList("As", "Ah"), hero.getCards());
        assertTrue(hero.getEquityPct() > 55D, "AA should be a clear favorite, was " + hero.getEquityPct());
        assertTrue(hero.getWinPct() <= hero.getEquityPct() + 0.001D);
    }

    @Test
    void exactBoardProducesExactResult() {
        // 河牌圈：公牌已有皇家同花顺，Hero 与 Villain 平分
        OddsRequest request = new OddsRequest();
        request.setHero(Arrays.asList("2c", "3d"));
        request.setVillains(Collections.singletonList(Arrays.asList("4c", "5d")));
        request.setBoard(Arrays.asList("As", "Ks", "Qs", "Js", "Ts"));
        request.setIterations(1_000);

        OddsResultVO result = calculator.calculate(request, 1L);

        assertEquals(100D, result.getPlayers().get(0).getTiePct(), 0.0001D);
        assertEquals(50D, result.getPlayers().get(0).getEquityPct(), 0.0001D);
        assertEquals(50D, result.getPlayers().get(1).getEquityPct(), 0.0001D);
    }

    @Test
    void rejectsDuplicateCards() {
        OddsRequest request = new OddsRequest();
        request.setHero(Arrays.asList("As", "Ah"));
        request.setVillains(Collections.singletonList(Arrays.asList("As", "Kh")));
        request.setIterations(1_000);
        assertThrows(BizException.class, () -> calculator.calculate(request, 1L));
    }
}
