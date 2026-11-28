package com.investapp.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Holding;
import com.investapp.model.HoldingValuation;
import com.investapp.model.PortfolioSummary;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortfolioServiceTest {
    private static long nextId = 1;

    private static Trade trade(String symbol, AssetCategory cat, TradeSide side, String qty, String price) {
        BigDecimal q = new BigDecimal(qty);
        BigDecimal p = new BigDecimal(price);
        return new Trade(nextId++, 1L, symbol, symbol, cat, side, q, p,
                q.multiply(p).setScale(2, java.math.RoundingMode.HALF_UP), BigDecimal.ZERO, LocalDateTime.now());
    }

    private static void assertNum(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    private static Holding only(PortfolioSummary s) {
        assertEquals(1, s.holdings().size());
        return s.holdings().get(0);
    }

    @Test
    void averageCostAcrossBuys() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of(
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "10", "100"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "10", "200")));
        Holding h = only(s);
        assertNum("20", h.quantity());
        assertNum("150", h.averageCost());
        assertNum("0", s.realizedPnl());
    }

    @Test
    void sellKeepsAverageAndRealizesPnl() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of(
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "10", "100"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "10", "200"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.SELL, "5", "300")));
        Holding h = only(s);
        assertNum("15", h.quantity());
        assertNum("150", h.averageCost());
        assertEquals(new BigDecimal("750.00"), s.realizedPnl());
    }

    @Test
    void fullSellRemovesHolding() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of(
                trade("BTC", AssetCategory.CRYPTO, TradeSide.BUY, "0.12345678", "50000"),
                trade("BTC", AssetCategory.CRYPTO, TradeSide.SELL, "0.12345678", "60000")));
        assertTrue(s.holdings().isEmpty());
        assertEquals(new BigDecimal("1234.57"), s.realizedPnl());
    }

    @Test
    void rebuyAfterFullSellResetsAverage() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of(
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "1", "100"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.SELL, "1", "100"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "2", "50")));
        assertNum("50", only(s).averageCost());
    }

    @Test
    void mixedAssetsAreSeparateAndSorted() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of(
                trade("BTC", AssetCategory.CRYPTO, TradeSide.BUY, "1", "100"),
                trade("MSFT", AssetCategory.STOCK, TradeSide.BUY, "1", "100"),
                trade("AAPL", AssetCategory.STOCK, TradeSide.BUY, "1", "100"),
                trade("GLD", AssetCategory.COMMODITY, TradeSide.BUY, "1", "100"),
                trade("SPY", AssetCategory.ETF, TradeSide.BUY, "1", "100")));
        List<String> symbols = new ArrayList<>();
        s.holdings().forEach(h -> symbols.add(h.symbol()));
        assertEquals(List.of("AAPL", "MSFT", "SPY", "GLD", "BTC"), symbols);
    }

    @Test
    void emptyTradesGiveEmptySummary() {
        PortfolioSummary s = PortfolioService.fromTrades(List.of());
        assertTrue(s.holdings().isEmpty());
        assertNum("0", s.realizedPnl());
    }

    @Test
    void valueComputesPnl() {
        Holding h = new Holding("AAPL", "Apple", AssetCategory.STOCK, new BigDecimal("15"), new BigDecimal("150"));
        Quote q = new Quote(new Asset("AAPL", "Apple", AssetCategory.STOCK, "AAPL"), new BigDecimal("120"),
                BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), PriceSource.LIVE);
        HoldingValuation v = PortfolioService.value(h, q);
        assertEquals(new BigDecimal("1800.00"), v.value());
        assertEquals(new BigDecimal("-450.00"), v.pnl());
        assertEquals(new BigDecimal("-20.00"), v.pnlPercent());
    }

    @Test
    void zeroAverageCostGivesZeroPercent() {
        Holding h = new Holding("X", "X", AssetCategory.STOCK, BigDecimal.ONE, BigDecimal.ZERO);
        Quote q = new Quote(new Asset("X", "X", AssetCategory.STOCK, "X"), new BigDecimal("10"),
                BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), PriceSource.LIVE);
        assertEquals(new BigDecimal("0.00"), PortfolioService.value(h, q).pnlPercent());
    }
}
