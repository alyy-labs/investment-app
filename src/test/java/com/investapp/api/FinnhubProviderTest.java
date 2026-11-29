package com.investapp.api;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.model.*;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinnhubProviderTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);
    private static final Asset AAPL = Assets.bySymbol("AAPL").orElseThrow();
    private static final Asset MSFT = Assets.bySymbol("MSFT").orElseThrow();

    @Test
    void parsesQuote() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=AAPL", "finnhub-quote-aapl.json");
        List<Quote> q = new FinnhubProvider(f, "KEY", CLOCK).getQuotes(AssetCategory.STOCK, List.of(AAPL));
        assertEquals(1, q.size());
        assertEquals(new BigDecimal("231.4"), q.get(0).price());
        assertEquals(new BigDecimal("1.85"), q.get(0).change());
        assertEquals(new BigDecimal("0.81"), q.get(0).changePercent());
        assertEquals(PriceSource.LIVE, q.get(0).source());
        assertEquals(CLOCK.instant(), q.get(0).asOf());
        assertTrue(f.requested.get(0).contains("symbol=AAPL&token=KEY"));
    }

    @Test
    void zeroPriceIsSkipped() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=AAPL", "finnhub-quote-aapl.json")
                .on("symbol=MSFT", "finnhub-quote-zero.json");
        List<Quote> q = new FinnhubProvider(f, "KEY", CLOCK).getQuotes(AssetCategory.STOCK, List.of(AAPL, MSFT));
        assertEquals(1, q.size());
        assertEquals("AAPL", q.get(0).asset().symbol());
    }

    @Test
    void allFailThrows() {
        FakeFetcher f = new FakeFetcher();
        assertThrows(IOException.class,
                () -> new FinnhubProvider(f, "KEY", CLOCK).getQuotes(AssetCategory.STOCK, List.of(AAPL, MSFT)));
    }

    @Test
    void allZeroThrows() {
        FakeFetcher f = new FakeFetcher().on("symbol=", "finnhub-quote-zero.json");
        assertThrows(IOException.class,
                () -> new FinnhubProvider(f, "KEY", CLOCK).getQuotes(AssetCategory.STOCK, List.of(AAPL)));
    }

    private static FinnhubProvider fast(HttpFetcher f) {
        return new FinnhubProvider(f, "KEY", CLOCK, 20);
    }

    @Test
    void fetchesInParallelAndKeepsInputOrder() throws IOException {
        List<Asset> assets = Assets.of(AssetCategory.STOCK);
        FakeFetcher f = new FakeFetcher().on("symbol=", "finnhub-quote-aapl.json").latency(200);
        long start = System.nanoTime();
        List<Quote> q = fast(f).getQuotes(AssetCategory.STOCK, assets);
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertEquals(10, q.size());
        for (int i = 0; i < assets.size(); i++) {
            assertEquals(assets.get(i), q.get(i).asset());
        }
        assertTrue(ms < 1500, "10 x 200 ms fetches should overlap, took " + ms + " ms");
    }

    @Test
    void failedSymbolIsOmittedOthersKept() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=AAPL", "finnhub-quote-aapl.json");
        List<Quote> q = fast(f).getQuotes(AssetCategory.STOCK, List.of(MSFT, AAPL));
        assertEquals(1, q.size());
        assertEquals("AAPL", q.get(0).asset().symbol());
    }

    @Test
    void retriesAFailedSymbolOnce() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=", "finnhub-quote-aapl.json").failFirst("symbol=MSFT", 1);
        List<Quote> q = fast(f).getQuotes(AssetCategory.STOCK, List.of(AAPL, MSFT));
        assertEquals(2, q.size());
        assertEquals(2, f.count("symbol=MSFT"));
        assertEquals(1, f.count("symbol=AAPL"));
    }

    @Test
    void neverRetriesMoreThanOnce() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=AAPL", "finnhub-quote-aapl.json");
        List<Quote> q = fast(f).getQuotes(AssetCategory.STOCK, List.of(AAPL, MSFT));
        assertEquals(1, q.size());
        assertEquals(2, f.count("symbol=MSFT"));
    }

    @Test
    void zeroPriceIsNotRetried() throws IOException {
        FakeFetcher f = new FakeFetcher().on("symbol=AAPL", "finnhub-quote-aapl.json")
                .on("symbol=MSFT", "finnhub-quote-zero.json");
        fast(f).getQuotes(AssetCategory.STOCK, List.of(AAPL, MSFT));
        assertEquals(1, f.count("symbol=MSFT"));
    }

    @Test
    void deadNetworkFailsFastInParallelWithOneRetryEach() {
        List<Asset> assets = Assets.of(AssetCategory.STOCK);
        FakeFetcher f = new FakeFetcher().latency(300);
        long start = System.nanoTime();
        assertThrows(IOException.class, () -> fast(f).getQuotes(AssetCategory.STOCK, assets));
        long ms = (System.nanoTime() - start) / 1_000_000;
        assertEquals(20, f.requested.size());
        // sequential would be 20 x 300 ms = 6 s; parallel is about 2 x 300 ms plus the pause
        assertTrue(ms < 2500, "dead network should take about two timeouts, took " + ms + " ms");
    }

    @Test
    void doesNotLeaveWorkerThreadsBehind() throws Exception {
        FakeFetcher f = new FakeFetcher().on("symbol=", "finnhub-quote-aapl.json");
        fast(f).getQuotes(AssetCategory.STOCK, Assets.of(AssetCategory.STOCK));
        Thread.sleep(300);
        long leaked = Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.isAlive() && t.getName().startsWith("finnhub-fetch")).count();
        assertEquals(0, leaked);
    }
}
