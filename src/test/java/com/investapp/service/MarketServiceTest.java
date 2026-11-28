package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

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
}
