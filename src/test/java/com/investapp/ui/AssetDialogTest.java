package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.investapp.model.TradeSide;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AssetDialogTest {
    @Test
    void confirmTextForBuy() {
        assertEquals("Buy 2 AAPL at $231.40 for $462.80?",
                AssetDialog.confirmText(TradeSide.BUY, new BigDecimal("2"), "AAPL", new BigDecimal("231.40")));
    }

    @Test
    void confirmTextForSellStripsTrailingZeros() {
        assertEquals("Sell 0.5 BTC at $60,000.00 for $30,000.00?",
                AssetDialog.confirmText(TradeSide.SELL, new BigDecimal("0.50000000"), "BTC",
                        new BigDecimal("60000")));
    }

    @Test
    void confirmTextShowsSubDollarPriceMatchingTotal() {
        assertEquals("Buy 1000 DOGE at $0.0612345 for $61.23?",
                AssetDialog.confirmText(TradeSide.BUY, new BigDecimal("1000"), "DOGE", new BigDecimal("0.0612345")));
    }

    @Test
    void successTexts() {
        assertEquals("Bought 2 AAPL", AssetDialog.successText(TradeSide.BUY, new BigDecimal("2.000"), "AAPL"));
        assertEquals("Sold 10 AAPL", AssetDialog.successText(TradeSide.SELL, new BigDecimal("1E+1"), "AAPL"));
    }

    @Test
    void estimateTextIsBlankForInvalidInput() {
        BigDecimal price = new BigDecimal("231.40");
        assertEquals("Estimated total: $462.80", AssetDialog.estimateText("2", price));
        assertEquals(" ", AssetDialog.estimateText("abc", price));
        assertEquals(" ", AssetDialog.estimateText("0", price));
        assertEquals(" ", AssetDialog.estimateText("", price));
    }
}
