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
}
