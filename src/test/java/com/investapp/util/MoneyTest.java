package com.investapp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {
    @Test
    void centsRoundsHalfUpToTwoDecimals() {
        assertEquals(new BigDecimal("2.35"), Money.cents(new BigDecimal("2.345")));
    }

    @Test
    void formatsPositiveAndNegativeCurrency() {
        assertEquals("$1,234.50", Money.format(new BigDecimal("1234.5")));
        assertEquals("-$5.00", Money.format(new BigDecimal("-5")));
    }

    @Test
    void signedAlwaysShowsSign() {
        assertEquals("+1.85", Money.signed(new BigDecimal("1.85")));
        assertEquals("-2.10", Money.signed(new BigDecimal("-2.10")));
    }

    @Test
    void percentShowsSignAndSymbol() {
        assertEquals("-0.50%", Money.percent(new BigDecimal("-0.5")));
        assertEquals("+0.81%", Money.percent(new BigDecimal("0.81")));
    }
}
