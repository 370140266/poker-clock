package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.SidePotRequest;
import com.pokerclock.model.vo.SidePotResultVO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SidePotCalculatorTest {

    private final SidePotCalculator calculator = new SidePotCalculator();

    @Test
    void splitsMainAndSidePotsAndReturnsUncalledBet() {
        SidePotResultVO result = calculator.calculate(request(
                player("A", 100, false),
                player("B", 200, false),
                player("C", 300, false)));

        assertEquals(600L, result.getTotal());
        assertEquals(2, result.getPots().size());
        SidePotResultVO.Pot main = result.getPots().get(0);
        assertEquals("主池", main.getLabel());
        assertEquals(300L, main.getAmount());
        assertEquals(Arrays.asList("A", "B", "C"), main.getEligibleNames());

        SidePotResultVO.Pot side = result.getPots().get(1);
        assertEquals("边池 1", side.getLabel());
        assertEquals(200L, side.getAmount());
        assertEquals(Arrays.asList("B", "C"), side.getEligibleNames());

        assertEquals(1, result.getReturned().size());
        assertEquals("C", result.getReturned().get(0).getPlayerName());
        assertEquals(100L, result.getReturned().get(0).getAmount());
        assertEquals(600L, potSum(result) + returnedSum(result));
    }

    @Test
    void foldedDeadMoneyStaysInTheLastPot() {
        SidePotResultVO result = calculator.calculate(request(
                player("A", 100, false),
                player("B", 200, true),
                player("C", 200, false)));

        assertEquals(500L, result.getTotal());
        assertEquals(2, result.getPots().size());
        SidePotResultVO.Pot main = result.getPots().get(0);
        assertEquals(300L, main.getAmount());
        assertEquals(Arrays.asList("A", "C"), main.getEligibleNames());
        SidePotResultVO.Pot side = result.getPots().get(1);
        assertEquals(200L, side.getAmount());
        assertEquals(Arrays.asList("C"), side.getEligibleNames());
        assertTrue(result.getReturned().isEmpty());
        assertEquals(500L, potSum(result));
    }

    @Test
    void foldedPlayerExcessIsReturnedBeforeLayering() {
        SidePotResultVO result = calculator.calculate(request(
                player("A", 100, false),
                player("B", 300, true),
                player("C", 200, false)));

        assertEquals(500L, result.getTotal());
        assertEquals(500L, potSum(result));
        SidePotResultVO.Returned returned = result.getReturned().get(0);
        assertEquals("B", returned.getPlayerName());
        assertEquals(100L, returned.getAmount());
        assertEquals(600L, potSum(result) + returnedSum(result));
    }

    @Test
    void singleActivePlayerTakesAllDeadMoney() {
        SidePotResultVO result = calculator.calculate(request(
                player("Winner", 100, false),
                player("Folded", 100, true)));

        assertEquals(1, result.getPots().size());
        assertEquals(200L, result.getPots().get(0).getAmount());
        assertEquals(Arrays.asList("Winner"), result.getPots().get(0).getEligibleNames());
    }

    @Test
    void rejectsInvalidRequests() {
        assertThrows(BizException.class, () -> calculator.calculate(null));
        assertThrows(BizException.class, () -> calculator.calculate(request()));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                player("A", 100, true), player("B", 50, true))));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                player("", 100, false), player("B", 50, false))));
        assertThrows(BizException.class, () -> calculator.calculate(request(
                player("A", -1, false), player("B", 50, false))));
    }

    private static SidePotRequest request(SidePotRequest.SidePotPlayer... players) {
        SidePotRequest request = new SidePotRequest();
        request.setPlayers(new ArrayList<SidePotRequest.SidePotPlayer>(Arrays.asList(players)));
        return request;
    }

    private static SidePotRequest.SidePotPlayer player(String name, long contribution, boolean folded) {
        SidePotRequest.SidePotPlayer player = new SidePotRequest.SidePotPlayer();
        player.setName(name);
        player.setContribution(contribution);
        player.setFolded(folded);
        return player;
    }

    private static long potSum(SidePotResultVO result) {
        long total = 0L;
        for (SidePotResultVO.Pot pot : result.getPots()) {
            total += pot.getAmount();
        }
        return total;
    }

    private static long returnedSum(SidePotResultVO result) {
        long total = 0L;
        for (SidePotResultVO.Returned returned : result.getReturned()) {
            total += returned.getAmount();
        }
        return total;
    }
}
