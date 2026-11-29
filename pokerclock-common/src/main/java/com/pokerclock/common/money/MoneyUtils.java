package com.pokerclock.common.money;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyUtils {

    private MoneyUtils() {
    }

    /** 元转分，四舍五入。 */
    public static long yuanToCents(BigDecimal yuan) {
        if (yuan == null) {
            return 0L;
        }
        return yuan.multiply(BigDecimal.valueOf(100L)).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    /** 分转元字符串，保留两位小数。 */
    public static String centsToYuan(long cents) {
        return BigDecimal.valueOf(cents).divide(BigDecimal.valueOf(100L), 2, RoundingMode.HALF_UP).toPlainString();
    }

    public static String format(long cents, String symbol) {
        String s = centsToYuan(cents);
        return (symbol == null ? "" : symbol) + s;
    }

    /** 百分比（0-100）作用于总额，向下取整到分。 */
    public static long percentOf(long total, double percent) {
        return BigDecimal.valueOf(total)
                .multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100L), 0, RoundingMode.FLOOR)
                .longValue();
    }
}
