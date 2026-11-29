package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.common.money.WeightedAllocator;
import com.pokerclock.model.entity.PayoutTemplateItem;
import com.pokerclock.model.vo.PayoutProjectionVO;
import com.pokerclock.model.vo.PayoutRowVO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PayoutCalculator {

    /**
     * 按参赛人数选择模板中匹配的人数区间，按百分比分配奖池，保证合计精确等于奖池。
     */
    public PayoutProjectionVO calculate(int entries, long prizePoolCents, Long templateId,
                                        List<PayoutTemplateItem> allItems) {
        PayoutProjectionVO projection = new PayoutProjectionVO();
        projection.setEntries(entries);
        projection.setPrizePoolCents(prizePoolCents);
        projection.setPaidPlaces(0);
        if (entries < 2 || allItems == null || allItems.isEmpty()) {
            return projection;
        }

        List<PayoutTemplateItem> candidates = new ArrayList<PayoutTemplateItem>();
        for (PayoutTemplateItem item : allItems) {
            if (templateId != null && !templateId.equals(item.getTemplateId())) {
                continue;
            }
            if (item.getPlayerMin() <= entries && entries <= item.getPlayerMax()) {
                candidates.add(item);
            }
        }
        if (candidates.isEmpty()) {
            return projection;
        }

        // 选择最窄的适用区间（更精确的配置优先）
        Map<String, Integer> widthMap = new HashMap<String, Integer>();
        int bestWidth = Integer.MAX_VALUE;
        for (PayoutTemplateItem item : candidates) {
            int width = item.getPlayerMax() - item.getPlayerMin();
            if (width < bestWidth) {
                bestWidth = width;
            }
        }
        final int chosenWidth = bestWidth;
        Map<String, Boolean> chosenRange = new HashMap<String, Boolean>();
        for (PayoutTemplateItem item : candidates) {
            if (item.getPlayerMax() - item.getPlayerMin() == chosenWidth) {
                chosenRange.put(item.getPlayerMin() + "-" + item.getPlayerMax(), Boolean.TRUE);
            }
        }
        List<PayoutTemplateItem> chosen = new ArrayList<PayoutTemplateItem>();
        for (PayoutTemplateItem item : candidates) {
            if (chosenRange.containsKey(item.getPlayerMin() + "-" + item.getPlayerMax())) {
                chosen.add(item);
            }
        }
        chosen.sort(new Comparator<PayoutTemplateItem>() {
            @Override
            public int compare(PayoutTemplateItem a, PayoutTemplateItem b) {
                return a.getRankNo().compareTo(b.getRankNo());
            }
        });

        BigDecimal percentageSum = BigDecimal.ZERO;
        for (PayoutTemplateItem item : chosen) {
            percentageSum = percentageSum.add(item.getPercentage());
        }
        if (percentageSum.subtract(BigDecimal.valueOf(100)).abs().compareTo(BigDecimal.valueOf(0.01)) > 0) {
            throw BizException.badRequest("奖励模板人数区间 " + chosen.get(0).getPlayerMin() + "-"
                    + chosen.get(0).getPlayerMax() + " 的比例合计应为 100%，当前为 " + percentageSum.stripTrailingZeros().toPlainString() + "%");
        }

        double[] weights = new double[chosen.size()];
        for (int i = 0; i < chosen.size(); i++) {
            weights[i] = chosen.get(i).getPercentage().doubleValue();
        }
        long[] amounts = WeightedAllocator.allocate(prizePoolCents, weights);
        for (int i = 0; i < chosen.size(); i++) {
            PayoutTemplateItem item = chosen.get(i);
            PayoutRowVO row = new PayoutRowVO();
            row.setRank(item.getRankNo());
            row.setPercentage(item.getPercentage());
            row.setAmountCents(amounts[i]);
            projection.getRows().add(row);
        }
        projection.setPaidPlaces(chosen.size());
        return projection;
    }
}
