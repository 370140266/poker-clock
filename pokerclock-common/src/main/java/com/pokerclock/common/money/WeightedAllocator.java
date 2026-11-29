package com.pokerclock.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 按权重分配一个整数总额（分），保证分配结果之和精确等于总额。
 * 先向下取整，剩余的分按小数部分从大到小依次补 1 分。
 */
public final class WeightedAllocator {

    private WeightedAllocator() {
    }

    public static long[] allocate(long total, double[] weights) {
        if (weights == null || weights.length == 0) {
            return new long[0];
        }
        if (total < 0) {
            throw new IllegalArgumentException("total must be >= 0");
        }
        int n = weights.length;
        long[] result = new long[n];
        if (total == 0) {
            return result;
        }

        double weightSum = 0D;
        for (double w : weights) {
            if (w < 0 || Double.isNaN(w) || Double.isInfinite(w)) {
                throw new IllegalArgumentException("weight must be a finite non-negative number");
            }
            weightSum += w;
        }
        if (weightSum <= 0D) {
            for (int i = 0; i < n; i++) {
                weights[i] = 1D;
            }
            weightSum = n;
        }

        BigDecimal totalBd = BigDecimal.valueOf(total);
        BigDecimal sumBd = BigDecimal.valueOf(weightSum);
        BigDecimal[] fractions = new BigDecimal[n];
        long allocated = 0L;

        for (int i = 0; i < n; i++) {
            BigDecimal exact = totalBd.multiply(BigDecimal.valueOf(weights[i]))
                    .divide(sumBd, 10, RoundingMode.HALF_UP);
            BigDecimal floor = exact.setScale(0, RoundingMode.FLOOR);
            result[i] = floor.longValue();
            fractions[i] = exact.subtract(floor);
            allocated += result[i];
        }

        long remainder = total - allocated;
        if (remainder <= 0) {
            return result;
        }

        List<Integer> order = new ArrayList<Integer>(n);
        for (int i = 0; i < n; i++) {
            order.add(i);
        }
        order.sort(new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int cmp = fractions[b].compareTo(fractions[a]);
                return cmp != 0 ? cmp : a.compareTo(b);
            }
        });

        for (int i = 0; i < remainder; i++) {
            result[order.get(i % n)] += 1L;
        }
        return result;
    }

    public static List<Long> allocateList(long total, List<Double> weights) {
        double[] arr = new double[weights.size()];
        for (int i = 0; i < weights.size(); i++) {
            arr[i] = weights.get(i);
        }
        long[] values = allocate(total, arr);
        List<Long> list = new ArrayList<Long>(values.length);
        for (long v : values) {
            list.add(v);
        }
        return list;
    }
}
