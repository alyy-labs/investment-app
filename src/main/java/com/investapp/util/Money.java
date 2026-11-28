package com.investapp.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Money rounding and display helpers. Money is always BigDecimal, scale 2, HALF_UP. */
public final class Money {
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
