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

class CoinGeckoProviderTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void parsesTwoQuotes() throws IOException {
        FakeFetcher f = new FakeFetcher().on("simple/price", "coingecko-price.json");
        List<Asset> assets = List.of(Assets.bySymbol("BTC").orElseThrow(), Assets.bySymbol("ETH").orElseThrow());
        List<Quote> q = new CoinGeckoProvider(f, CLOCK).getQuotes(AssetCategory.CRYPTO, assets);
        assertEquals(2, q.size());
        assertTrue(f.requested.get(0).contains("ids=bitcoin,ethereum"));
        Quote btc = q.get(0);
        assertEquals(new BigDecimal("67000.12"), btc.price());
        assertEquals(new BigDecimal("1.50"), btc.changePercent());
        // 67000.12 - 67000.12/1.015 = 990.15
        assertEquals(new BigDecimal("990.15"), btc.change());
        assertEquals(PriceSource.LIVE, btc.source());
        assertEquals(CLOCK.instant(), btc.asOf());
        assertTrue(q.get(1).change().signum() < 0);
    }

    @Test
    void subDollarCoinKeepsSubCentChange() throws IOException {
        HttpFetcher f = url -> "{\"dogecoin\":{\"usd\":0.0612,\"usd_24h_change\":-1.37}}";
        Quote doge = new CoinGeckoProvider(f, CLOCK)
                .getQuotes(AssetCategory.CRYPTO, List.of(Assets.bySymbol("DOGE").orElseThrow())).get(0);
        // 0.0612 - 0.0612/0.9863 = -0.000850086..., kept to 8 decimals
        assertEquals(new BigDecimal("-0.00085009"), doge.change());
        assertEquals(new BigDecimal("-1.37"), doge.changePercent());
    }

    @Test
    void retriesTheBatchCallOnce() throws IOException {
        FakeFetcher f = new FakeFetcher().on("simple/price", "coingecko-price.json").failFirst("simple/price", 1);
        List<Asset> assets = List.of(Assets.bySymbol("BTC").orElseThrow(), Assets.bySymbol("ETH").orElseThrow());
        List<Quote> q = new CoinGeckoProvider(f, CLOCK, 20).getQuotes(AssetCategory.CRYPTO, assets);
        assertEquals(2, q.size());
        assertEquals(2, f.requested.size());
    }

    @Test
    void givesUpAfterOneRetry() {
        FakeFetcher f = new FakeFetcher().on("simple/price", "coingecko-price.json").failFirst("simple/price", 5);
        assertThrows(IOException.class, () -> new CoinGeckoProvider(f, CLOCK, 20)
                .getQuotes(AssetCategory.CRYPTO, List.of(Assets.bySymbol("BTC").orElseThrow())));
        assertEquals(2, f.requested.size());
    }

    @Test
    void noRetryWhenFirstCallSucceeds() throws IOException {
        FakeFetcher f = new FakeFetcher().on("simple/price", "coingecko-price.json");
        new CoinGeckoProvider(f, CLOCK, 20)
                .getQuotes(AssetCategory.CRYPTO, List.of(Assets.bySymbol("BTC").orElseThrow()));
        assertEquals(1, f.requested.size());
    }

    @Test
    void fetchFailureThrows() {
        assertThrows(IOException.class, () -> new CoinGeckoProvider(new FakeFetcher(), CLOCK)
                .getQuotes(AssetCategory.CRYPTO, List.of(Assets.bySymbol("BTC").orElseThrow())));
    }
}
