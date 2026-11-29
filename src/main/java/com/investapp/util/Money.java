package com.investapp.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Money rounding and display helpers. Balances and totals are always BigDecimal, scale 2, HALF_UP. Unit prices of
 * cheap assets (e.g. DOGE at $0.0612) need more decimals: see {@link #formatPrice}.
 */
public final class Money {
    private static final int MAX_PRICE_DECIMALS = 8;

    private Money() {}

    public static BigDecimal cents(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    /** e.g. $1,234.56 or -$5.00. */
    public static String format(BigDecimal value) {
        BigDecimal v = cents(value);
        String s = NumberFormat.getCurrencyInstance(Locale.US).format(v.abs());
        return v.signum() < 0 ? "-" + s : s;
    }

    /**
     * A unit price as shown: cents from $1 up; below $1, up to 8 decimals (HALF_UP) with trailing zeros stripped but
     * at least 2. e.g. 1234.5 -> 1234.50, 0.0612345 -> 0.0612345, 0.004 -> 0.004, 0.5 -> 0.50.
     */
    public static BigDecimal roundPrice(BigDecimal value) {
        if (value.abs().compareTo(BigDecimal.ONE) >= 0) {
            return cents(value);
        }
        BigDecimal r = value.setScale(MAX_PRICE_DECIMALS, RoundingMode.HALF_UP).stripTrailingZeros();
        return r.scale() < 2 ? r.setScale(2) : r;
    }

    /** e.g. $1,234.50, $0.0612345, $0.004, -$0.0012. */
    public static String formatPrice(BigDecimal value) {
        BigDecimal p = roundPrice(value);
        NumberFormat nf = NumberFormat.getCurrencyInstance(Locale.US);
        nf.setMinimumFractionDigits(p.scale());
        nf.setMaximumFractionDigits(p.scale());
        String s = nf.format(p.abs());
        return p.signum() < 0 ? "-" + s : s;
    }

    /** A price change with an explicit + for rises, e.g. +$2.96, -$0.0012, $0.00. */
    public static String signedPrice(BigDecimal value) {
        return roundPrice(value).signum() > 0 ? "+" + formatPrice(value) : formatPrice(value);
    }

    /** Plain number with an explicit sign, e.g. +1.85 or -2.10. */
    public static String signed(BigDecimal value) {
        BigDecimal v = cents(value);
        return (v.signum() < 0 ? "-" : "+") + v.abs().toPlainString();
    }

    /** Percentage with an explicit sign, e.g. +0.81%. */
    public static String percent(BigDecimal value) {
        return signed(value) + "%";
    }
}
