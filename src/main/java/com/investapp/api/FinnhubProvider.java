package com.investapp.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class FinnhubProvider implements MarketDataProvider {
    /** Free tier allows 60 calls/min; a refresh makes at most 2 x 10 calls. */
    static final int MAX_PARALLEL = 10;
    static final long RETRY_PAUSE_MILLIS = 300;
    private static final AtomicInteger POOL_IDS = new AtomicInteger();

    private final HttpFetcher fetcher;
    private final String apiKey;
    private final Clock clock;
    private final long retryPauseMillis;

    public FinnhubProvider(HttpFetcher fetcher, String apiKey, Clock clock) {
        this(fetcher, apiKey, clock, RETRY_PAUSE_MILLIS);
    }

    public FinnhubProvider(HttpFetcher fetcher, String apiKey, Clock clock, long retryPauseMillis) {
        this.fetcher = fetcher;
        this.apiKey = apiKey;
        this.clock = clock;
        this.retryPauseMillis = retryPauseMillis;
    }

    /**
     * Fetches every asset in parallel (at most {@link #MAX_PARALLEL} at once), each with one retry. A symbol that
     * still fails is left out; the result keeps the input order. Throws only when nothing at all succeeded.
     */
    @Override
    public List<Quote> getQuotes(AssetCategory category, List<Asset> assets) throws IOException {
        if (assets.isEmpty()) {
            return List.of();
        }
        int poolId = POOL_IDS.incrementAndGet();
        AtomicInteger threadIds = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(MAX_PARALLEL, assets.size()), r -> {
            Thread t = new Thread(r, "finnhub-fetch-" + poolId + "-" + threadIds.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        List<Future<Quote>> futures = new ArrayList<>(assets.size());
        List<Quote> quotes = new ArrayList<>();
        Exception last = null;
        try {
            for (Asset asset : assets) {
                futures.add(pool.submit(() -> fetchWithRetry(asset)));
            }
            for (Future<Quote> future : futures) {
                try {
                    Quote q = future.get();
                    if (q != null) {
                        quotes.add(q);
                    }
                } catch (ExecutionException e) {
                    last = e.getCause() instanceof Exception cause ? cause : e;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while fetching Finnhub quotes");
        } finally {
            pool.shutdownNow();
        }
        if (quotes.isEmpty()) {
            throw new IOException("Finnhub returned no usable quotes", last);
        }
        return quotes;
    }

    /** One attempt, then one retry after a short pause if it threw. A null result (no price) is not retried. */
    private Quote fetchWithRetry(Asset asset) throws IOException, InterruptedException {
        try {
            return fetchOne(asset);
        } catch (IOException | RuntimeException first) {
            Thread.sleep(retryPauseMillis);
            return fetchOne(asset);
        }
    }

    private Quote fetchOne(Asset asset) throws IOException {
        String url = "https://finnhub.io/api/v1/quote?symbol=" + asset.apiId() + "&token=" + apiKey;
        JsonObject o = JsonParser.parseString(fetcher.get(url)).getAsJsonObject();
        BigDecimal price = number(o, "c");
        if (price == null || price.signum() == 0) {
            return null;
        }
        if (price.scale() > 8) {
            price = price.setScale(8, RoundingMode.HALF_UP);
        }
        BigDecimal change = number(o, "d");
        BigDecimal pct = number(o, "dp");
        return new Quote(asset, price,
                (change == null ? BigDecimal.ZERO : change).setScale(2, RoundingMode.HALF_UP),
                (pct == null ? BigDecimal.ZERO : pct).setScale(2, RoundingMode.HALF_UP),
                Instant.now(clock), PriceSource.LIVE);
    }

    private static BigDecimal number(JsonObject o, String field) {
        JsonElement e = o.get(field);
        return e == null || e.isJsonNull() ? null : e.getAsBigDecimal();
    }
}
