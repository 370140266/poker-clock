package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.SidePotRequest;
import com.pokerclock.model.vo.SidePotResultVO;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public class SidePotCalculator {

    public SidePotResultVO calculate(SidePotRequest request) {
        if (request == null || request.getPlayers() == null || request.getPlayers().size() < 1) {
            throw BizException.badRequest("请至少输入一名玩家");
        }
        List<SidePotRequest.SidePotPlayer> players = new ArrayList<SidePotRequest.SidePotPlayer>();
        for (SidePotRequest.SidePotPlayer p : request.getPlayers()) {
            if (p.getName() == null || p.getName().trim().isEmpty()) {
                throw BizException.badRequest("玩家名称不能为空");
            }
            if (p.getContribution() == null || p.getContribution() < 0) {
                throw BizException.badRequest("投入筹码必须为非负数");
            }
            players.add(p);
        }
        boolean hasActive = false;
        for (SidePotRequest.SidePotPlayer p : players) {
            if (!Boolean.TRUE.equals(p.getFolded())) {
                hasActive = true;
                break;
            }
        }
        if (!hasActive) {
            throw BizException.badRequest("至少需要一名未弃牌玩家");
        }

        long maxActive = 0L;
        for (SidePotRequest.SidePotPlayer p : players) {
            if (!Boolean.TRUE.equals(p.getFolded())) {
                maxActive = Math.max(maxActive, p.getContribution());
            }
        }

        SidePotResultVO result = new SidePotResultVO();
        Map<String, Long> returnedMap = new LinkedHashMap<String, Long>();
        long effectiveTotal = 0L;
        Map<String, Long> effective = new LinkedHashMap<String, Long>();
        for (SidePotRequest.SidePotPlayer p : players) {
            long contribution = p.getContribution();
            if (Boolean.TRUE.equals(p.getFolded()) && contribution > maxActive) {
                long excess = contribution - maxActive;
                returnedMap.put(p.getName(), excess);
                contribution = maxActive;
            }
            effective.put(p.getName(), contribution);
            effectiveTotal += contribution;
        }
        result.setTotal(effectiveTotal);

        TreeSet<Long> levels = new TreeSet<Long>();
        for (Long v : effective.values()) {
            if (v > 0) {
                levels.add(v);
            }
        }

        long previous = 0L;
        int potIndex = 0;
        for (long level : levels) {
            long layerAmount = 0L;
            long deadMoney = 0L;
            List<String> eligible = new ArrayList<String>();
            for (SidePotRequest.SidePotPlayer p : players) {
                long contrib = effective.get(p.getName());
                long inLayer = Math.min(contrib, level) - Math.min(contrib, previous);
                layerAmount += inLayer;
                if (Boolean.TRUE.equals(p.getFolded())) {
                    deadMoney += inLayer;
                } else if (contrib >= level) {
                    eligible.add(p.getName());
                }
            }
            if (layerAmount > 0) {
                if (eligible.size() >= 2 || (eligible.size() == 1 && deadMoney > 0)) {
                    // 只有一名有资格玩家但该层含弃牌死钱时，该层仍构成底池，由唯一玩家赢得
                    SidePotResultVO.Pot pot = new SidePotResultVO.Pot();
                    pot.setLabel(potIndex == 0 ? "主池" : "边池 " + potIndex);
                    pot.setAmount(layerAmount);
                    pot.setEligibleNames(eligible);
                    result.getPots().add(pot);
                    potIndex++;
                } else if (eligible.size() == 1) {
                    // 该层全部是唯一有资格玩家无人跟注的筹码，退回
                    String name = eligible.get(0);
                    Long old = returnedMap.get(name);
                    returnedMap.put(name, old == null ? layerAmount : old + layerAmount);
                }
            }
            previous = level;
        }

        for (Map.Entry<String, Long> e : returnedMap.entrySet()) {
            SidePotResultVO.Returned r = new SidePotResultVO.Returned();
            r.setPlayerName(e.getKey());
            r.setAmount(e.getValue());
            result.getReturned().add(r);
        }
        return result;
    }
}
