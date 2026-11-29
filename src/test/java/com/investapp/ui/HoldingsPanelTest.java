package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.Holding;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HoldingsPanelTest {
    private static Holding holding(String symbol, AssetCategory cat, String qty, String avg) {
        return new Holding(symbol, symbol, cat, new BigDecimal(qty), new BigDecimal(avg));
    }

    private static Quote quote(String symbol, String price) {
        return new Quote(Assets.bySymbol(symbol).orElseThrow(), new BigDecimal(price), BigDecimal.ZERO,
                BigDecimal.ZERO, Instant.EPOCH, PriceSource.LIVE);
    }

    @Test
    void totalsSumCostValueAndRowPnl() {
        List<HoldingsPanel.Row> rows = List.of(
                HoldingsPanel.Row.of(holding("AAPL", AssetCategory.STOCK, "1", "200.00"), quote("AAPL", "210.50")),
                HoldingsPanel.Row.of(holding("BTC", AssetCategory.CRYPTO, "0.5", "60000"), quote("BTC", "58000")));
        HoldingsPanel.Totals t = HoldingsPanel.totals(rows);
        assertEquals(new BigDecimal("30200.00"), t.invested());
        assertEquals(new BigDecimal("29210.50"), t.value());
        assertEquals(new BigDecimal("-989.50"), t.unrealised());
        assertTrue(t.complete());
    }

    @Test
    void totalsAreIncompleteWhenARowHasNoPrice() {
        HoldingsPanel.Row unpriced = HoldingsPanel.Row.of(holding("AAPL", AssetCategory.STOCK, "2", "100"), null);
        assertNull(unpriced.valuation());
        HoldingsPanel.Totals t = HoldingsPanel.totals(List.of(unpriced));
        assertEquals(new BigDecimal("200.00"), t.invested());
        assertFalse(t.complete());
    }

    @Test
    void emptyHoldingsTotalZero() {
        HoldingsPanel.Totals t = HoldingsPanel.totals(List.of());
        assertEquals(new BigDecimal("0.00"), t.invested());
        assertEquals(new BigDecimal("0.00"), t.unrealised());
        assertTrue(t.complete());
    }

    @Test
    void modelPatchesOnlyMatchingRows() {
        HoldingsPanel.HoldingsTableModel m = new HoldingsPanel.HoldingsTableModel();
        m.setRows(List.of(holding("AAPL", AssetCategory.STOCK, "1", "200")), Map.of());
        assertNull(m.getValueAt(0, 4));
        assertFalse(m.mergeQuotes(List.of(quote("MSFT", "400"))));
        assertTrue(m.mergeQuotes(List.of(quote("AAPL", "210"))));
        assertEquals(new BigDecimal("210"), m.getValueAt(0, 4));
        assertEquals(new BigDecimal("10.00"), m.getValueAt(0, 6));
    }
}
