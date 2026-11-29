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
    void formatPriceKeepsSubDollarPrecision() {
        assertEquals("$0.0612345", Money.formatPrice(new BigDecimal("0.0612345")));
        assertEquals("$0.004", Money.formatPrice(new BigDecimal("0.004")));
        assertEquals("$0.50", Money.formatPrice(new BigDecimal("0.5")));
        assertEquals("$0.12345679", Money.formatPrice(new BigDecimal("0.123456789")));
        assertEquals("$0.00", Money.formatPrice(new BigDecimal("0.000000001")));
        assertEquals("$1.00", Money.formatPrice(new BigDecimal("0.999999999")));
    }

    @Test
    void formatPriceUsesCentsAndGroupingFromOneDollar() {
        assertEquals("$1,234.50", Money.formatPrice(new BigDecimal("1234.5")));
        assertEquals("$59,162.00", Money.formatPrice(new BigDecimal("59162")));
        assertEquals("$1.24", Money.formatPrice(new BigDecimal("1.2351")));
        assertEquals("-$1,234.50", Money.formatPrice(new BigDecimal("-1234.5")));
    }

    @Test
    void signedPriceMatchesSignStyle() {
        assertEquals("-$0.0012", Money.signedPrice(new BigDecimal("-0.0012")));
        assertEquals("+$0.0012", Money.signedPrice(new BigDecimal("0.0012")));
        assertEquals("+$2.96", Money.signedPrice(new BigDecimal("2.96")));
        assertEquals("-$442.80", Money.signedPrice(new BigDecimal("-442.8")));
        assertEquals("$0.00", Money.signedPrice(BigDecimal.ZERO));
    }

    @Test
    void formatStaysAtCentsForBalances() {
        assertEquals("$0.06", Money.format(new BigDecimal("0.0612345")));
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
