package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.api.FinnhubProvider;
import com.investapp.api.HttpFetcher;
import com.investapp.api.MarketDataProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MarketServiceTest {

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-11-29T12:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(long seconds) { now = now.plus(Duration.ofSeconds(seconds)); }
    }

    static class CountingProvider implements MarketDataProvider {
        int calls;
        boolean fail;
        int dropLast;
        final List<List<Asset>> requests = new ArrayList<>();
        final Clock clock;
        CountingProvider(Clock clock) { this.clock = clock; }

        @Override
        public List<Quote> getQuotes(AssetCategory category, List<Asset> assets) throws IOException {
            calls++;
            requests.add(assets);
            if (fail) throw new IOException("down");
            List<Quote> out = new ArrayList<>();
            for (Asset a : assets.subList(0, assets.size() - dropLast)) {
                out.add(new Quote(a, new BigDecimal("100.5"), BigDecimal.ONE, BigDecimal.ONE,
                        clock.instant(), PriceSource.LIVE));
            }
            return out;
        }
    }

    MutableClock clock;
    CountingProvider provider;
    MarketService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        provider = new CountingProvider(clock);
        service = new MarketService(Map.of(AssetCategory.STOCK, provider), SnapshotStore.loadDefault(), clock);
    }

    @Test
    void cachesWithin60sAndRefetchesAfter() {
        service.quotes(AssetCategory.STOCK, false);
        clock.advance(59);
        service.quotes(AssetCategory.STOCK, false);
        assertEquals(1, provider.calls);
        clock.advance(2);
        service.quotes(AssetCategory.STOCK, false);
        assertEquals(2, provider.calls);
    }

    @Test
    void refetchesAtExactly60s() {
        service.quotes(AssetCategory.STOCK, false);
        clock.advance(60);
        service.quotes(AssetCategory.STOCK, false);
        assertEquals(2, provider.calls);
    }

    @Test
    void forceRefreshAlwaysCallsProvider() {
        service.quotes(AssetCategory.STOCK, true);
        service.quotes(AssetCategory.STOCK, true);
        assertEquals(2, provider.calls);
    }

    @Test
    void providerFailureFallsBackToSnapshot() {
        provider.fail = true;
        List<Quote> quotes = service.quotes(AssetCategory.STOCK, false);
        assertEquals(10, quotes.size());
        assertTrue(quotes.stream().allMatch(q -> q.source() == PriceSource.SNAPSHOT));
        assertEquals(Assets.of(AssetCategory.STOCK).get(0), quotes.get(0).asset());
    }

    @Test
    void missingAssetFilledFromSnapshot() {
        provider.dropLast = 1;
        List<Quote> quotes = service.quotes(AssetCategory.STOCK, false);
        assertEquals(10, quotes.size());
        for (int i = 0; i < 9; i++) assertEquals(PriceSource.LIVE, quotes.get(i).source());
        assertEquals(PriceSource.SNAPSHOT, quotes.get(9).source());
        assertEquals(Assets.of(AssetCategory.STOCK).get(9), quotes.get(9).asset());
    }

    @Test
    void realFinnhubPartialFailureKeepsOrderAndFillsSnapshot() {
        List<Asset> stocks = Assets.of(AssetCategory.STOCK);
        String failing = "symbol=" + stocks.get(3).apiId() + "&";
        HttpFetcher fetcher = url -> {
            if (url.contains(failing)) throw new IOException("down");
            return "{\"c\":123.45,\"d\":1.0,\"dp\":0.5}";
        };
        MarketService s = new MarketService(
                Map.of(AssetCategory.STOCK, new FinnhubProvider(fetcher, "KEY", clock, 10)),
                SnapshotStore.loadDefault(), clock);
        List<Quote> quotes = s.quotes(AssetCategory.STOCK, false);
        assertEquals(10, quotes.size());
        for (int i = 0; i < 10; i++) {
            assertEquals(stocks.get(i), quotes.get(i).asset());
            assertEquals(i == 3 ? PriceSource.SNAPSHOT : PriceSource.LIVE, quotes.get(i).source());
        }
    }

    @Test
    void categoryWithoutProviderUsesSnapshot() {
        List<Quote> quotes = service.quotes(AssetCategory.CRYPTO, false);
        assertEquals(10, quotes.size());
        assertTrue(quotes.stream().allMatch(q -> q.source() == PriceSource.SNAPSHOT));
    }

    @Test
    void listenerReceivesCategoryAndQuotes() {
        List<AssetCategory> cats = new ArrayList<>();
        List<List<Quote>> lists = new ArrayList<>();
        service.addListener((c, q) -> { cats.add(c); lists.add(q); });
        List<Quote> result = service.quotes(AssetCategory.STOCK, false);
        assertEquals(List.of(AssetCategory.STOCK), cats);
        assertEquals(result, lists.get(0));
    }

    @Test
    void removedListenerIsNotNotified() {
        List<Integer> seen = new ArrayList<>();
        PriceListener listener = (c, q) -> seen.add(q.size());
        service.addListener(listener);
        service.removeListener(listener);
        service.quotes(AssetCategory.STOCK, true);
        service.freshQuote(Assets.of(AssetCategory.STOCK).get(0));
        assertEquals(List.of(), seen);
    }

    @Test
    void snapshotTakenOnComesFromSnapshot() {
        assertEquals(SnapshotStore.loadDefault().takenOn(), service.snapshotTakenOn());
    }

    @Test
    void throwingListenerDoesNotBreakQuotes() {
        service.addListener((c, q) -> { throw new IllegalStateException("boom"); });
        List<Integer> seen = new ArrayList<>();
        service.addListener((c, q) -> seen.add(q.size()));
        assertEquals(10, service.quotes(AssetCategory.STOCK, false).size());
        assertEquals(List.of(10), seen);
    }

    @Test
    void cachedLookupBySymbol() {
        assertTrue(service.cached("AAPL").isEmpty());
        service.quotes(AssetCategory.STOCK, false);
        assertEquals(PriceSource.LIVE, service.cached("AAPL").orElseThrow().source());
    }

    @Test
    void freshQuoteCallsProviderWithSingleAsset() {
        Asset aapl = Assets.of(AssetCategory.STOCK).get(0);
        Quote q = service.freshQuote(aapl);
        assertEquals(1, provider.calls);
        assertEquals(List.of(aapl), provider.requests.get(0));
        assertEquals(PriceSource.LIVE, q.source());
        assertEquals(q, service.cached("AAPL").orElseThrow());
    }

    @Test
    void freshQuoteFallsBackToSnapshot() {
        provider.fail = true;
        Asset aapl = Assets.of(AssetCategory.STOCK).get(0);
        assertEquals(PriceSource.SNAPSHOT, service.freshQuote(aapl).source());
    }

    @Test
    void listenerNotCalledOnCacheHit() {
        List<Integer> seen = new ArrayList<>();
        service.addListener((c, q) -> seen.add(q.size()));
        service.quotes(AssetCategory.STOCK, false);
        service.quotes(AssetCategory.STOCK, false);
        assertEquals(1, seen.size());
    }

    @Test
    void listenerCanCallQuotesWithoutRecursion() {
        List<Integer> depth = new ArrayList<>();
        service.addListener((c, q) -> {
            depth.add(service.quotes(c, false).size());
        });
        assertEquals(10, service.quotes(AssetCategory.STOCK, false).size());
        assertEquals(List.of(10), depth);
        assertEquals(1, provider.calls);
    }

    @Test
    void cachedDoesNotBlockDuringFetch() throws Exception {
        java.util.concurrent.CountDownLatch entered = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        MarketDataProvider blocking = (cat, assets) -> {
            entered.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return List.of();
        };
        MarketService svc = new MarketService(Map.of(AssetCategory.STOCK, blocking),
                SnapshotStore.loadDefault(), clock);
        Thread fetcher = new Thread(() -> svc.quotes(AssetCategory.STOCK, false));
        fetcher.start();
        try {
            assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS));
            java.util.concurrent.CompletableFuture<Object> f =
                    java.util.concurrent.CompletableFuture.supplyAsync(() -> svc.cached("AAPL"));
            assertTrue(f.get(1, java.util.concurrent.TimeUnit.SECONDS).toString().length() > 0);
        } finally {
            release.countDown();
            fetcher.join(5000);
        }
    }

    @Test
    void freshQuotePatchesCategoryCacheAndNotifies() {
        service.quotes(AssetCategory.STOCK, false);
        List<List<Quote>> lists = new ArrayList<>();
        service.addListener((c, q) -> lists.add(q));
        Asset aapl = Assets.of(AssetCategory.STOCK).get(0);
        provider.fail = true;
        Quote fresh = service.freshQuote(aapl);
        assertEquals(PriceSource.SNAPSHOT, fresh.source());
        assertEquals(1, lists.size());
        assertEquals(fresh, lists.get(0).get(0));
        assertEquals(10, lists.get(0).size());
        int callsBefore = provider.calls;
        List<Quote> again = service.quotes(AssetCategory.STOCK, false);
        assertEquals(callsBefore, provider.calls);
        assertEquals(fresh, again.get(0));
        assertEquals(PriceSource.LIVE, again.get(1).source());
    }

    @Test
    void freshQuoteWithoutCategoryEntryNotifiesSingleQuote() {
        List<List<Quote>> lists = new ArrayList<>();
        service.addListener((c, q) -> lists.add(q));
        Quote q = service.freshQuote(Assets.of(AssetCategory.STOCK).get(0));
        assertEquals(List.of(List.of(q)), lists);
    }
}
