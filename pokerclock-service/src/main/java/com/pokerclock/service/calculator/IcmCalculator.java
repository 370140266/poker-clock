package com.pokerclock.service.calculator;

import com.pokerclock.common.exception.BizException;
import com.pokerclock.common.money.WeightedAllocator;
import com.pokerclock.model.dto.IcmRequest;
import com.pokerclock.model.vo.IcmResultVO;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * ICM（Malmuth-Harville）与 Chip Chop 计算。使用子集 DP，最多 12 人。
 */
public class IcmCalculator {

    private static final int MAX_PLAYERS = 12;

    public IcmResultVO calculate(IcmRequest request) {
        if (request == null || request.getStacks() == null || request.getStacks().isEmpty()) {
            throw BizException.badRequest("请填写筹码量");
        }
        int n = request.getStacks().size();
        if (n < 2 || n > MAX_PLAYERS) {
            throw BizException.badRequest("ICM 计算支持 2-" + MAX_PLAYERS + " 人");
        }
        if (request.getPayouts() == null || request.getPayouts().isEmpty()) {
            throw BizException.badRequest("请填写奖金结构");
        }
        double[] stacks = new double[n];
        long stackSumAll = 0L;
        for (int i = 0; i < n; i++) {
            Long stack = request.getStacks().get(i);
            if (stack == null || stack <= 0) {
                throw BizException.badRequest("筹码量必须大于 0");
            }
            stacks[i] = stack;
            stackSumAll += stack;
        }
        long[] payouts = new long[request.getPayouts().size()];
        long totalPrize = 0L;
        for (int i = 0; i < payouts.length; i++) {
            Long p = request.getPayouts().get(i);
            if (p == null || p < 0) {
                throw BizException.badRequest("奖金不能为负数");
            }
            payouts[i] = p;
            totalPrize += p;
        }

        int fullMask = (1 << n) - 1;
        double[] stackSum = new double[1 << n];
        int[] count = new int[1 << n];
        for (int mask = 1; mask <= fullMask; mask++) {
            int low = Integer.numberOfTrailingZeros(mask);
            int prev = mask & (mask - 1);
            stackSum[mask] = stackSum[prev] + stacks[low];
            count[mask] = count[prev] + 1;
        }

        double[][] memo = new double[1 << n][];
        double[] expected = solve(fullMask, n, stacks, stackSum, count, payouts, memo);

        IcmResultVO result = new IcmResultVO();
        result.setTotalPrizeCents(totalPrize);

        long[] icmAmounts = allocateExact(expected, totalPrize);
        double[] weights = new double[n];
        for (int i = 0; i < n; i++) {
            weights[i] = stacks[i];
        }
        long[] chopAmounts = WeightedAllocator.allocate(totalPrize, weights);

        List<String> names = request.getNames();
        for (int i = 0; i < n; i++) {
            IcmResultVO.Row row = new IcmResultVO.Row();
            String name = names != null && names.size() > i && names.get(i) != null
                    && !names.get(i).trim().isEmpty() ? names.get(i).trim() : "玩家" + (i + 1);
            row.setName(name);
            row.setStack((long) stacks[i]);
            row.setChipSharePct(round(stacks[i] * 100D / stackSumAll));
            row.setIcmCents(icmAmounts[i]);
            row.setChipChopCents(chopAmounts[i]);
            row.setIcmPct(round(icmAmounts[i] * 100D / Math.max(1L, totalPrize)));
            result.getRows().add(row);
        }
        result.getRows().sort(new Comparator<IcmResultVO.Row>() {
            @Override
            public int compare(IcmResultVO.Row a, IcmResultVO.Row b) {
                return b.getIcmCents().compareTo(a.getIcmCents());
            }
        });
        return result;
    }

    private double[] solve(int mask, int n, double[] stacks, double[] stackSum, int[] count,
                           long[] payouts, double[][] memo) {
        if (memo[mask] != null) {
            return memo[mask];
        }
        int remaining = count[mask];
        double[] result = new double[n];
        if (remaining == 1) {
            int only = Integer.numberOfTrailingZeros(mask);
            // 只剩一人时，该玩家获得剩余名次中最后一个名次的奖金
            result[only] = payoutAt(payouts, n);
            memo[mask] = result;
            return result;
        }
        double total = stackSum[mask];
        int bits = mask;
        // 当前子集争夺的名次区间为第 (n - remaining + 1) 名至第 n 名
        int position = n - remaining + 1;
        while (bits != 0) {
            int i = Integer.numberOfTrailingZeros(bits);
            bits &= bits - 1;
            double probability = stacks[i] / total;
            result[i] += probability * payoutAt(payouts, position);
            int subMask = mask & ~(1 << i);
            double[] sub = solve(subMask, n, stacks, stackSum, count, payouts, memo);
            for (int j = 0; j < n; j++) {
                if (j != i && (subMask & (1 << j)) != 0) {
                    result[j] += probability * sub[j];
                }
            }
        }
        memo[mask] = result;
        return result;
    }

    private long payoutAt(long[] payouts, int position) {
        return position >= 1 && position <= payouts.length ? payouts[position - 1] : 0L;
    }

    private long[] allocateExact(double[] expected, long total) {
        int n = expected.length;
        long[] result = new long[n];
        long allocated = 0L;
        double[] frac = new double[n];
        for (int i = 0; i < n; i++) {
            long floor = (long) Math.floor(expected[i] + 1e-9);
            result[i] = floor;
            frac[i] = expected[i] - floor;
            allocated += floor;
        }
        long remainder = total - allocated;
        List<Integer> order = new ArrayList<Integer>();
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        order.sort(new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int cmp = Double.compare(frac[b], frac[a]);
                return cmp != 0 ? cmp : a.compareTo(b);
            }
        });
        for (int k = 0; k < remainder; k++) {
            result[order.get(k % n)] += 1L;
        }
        return result;
    }

    private static double round(double value) {
        return Math.round(value * 100D) / 100D;
    }
}
