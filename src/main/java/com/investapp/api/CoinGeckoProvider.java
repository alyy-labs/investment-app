package com.investapp.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import com.investapp.util.Money;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class CoinGeckoProvider implements MarketDataProvider {
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private final HttpFetcher fetcher;
    private static final long RETRY_PAUSE_MILLIS = 300;
    private final Clock clock;
    private final long retryPauseMillis;

    public CoinGeckoProvider(HttpFetcher fetcher, Clock clock) {
        this(fetcher, clock, RETRY_PAUSE_MILLIS);
    }

    CoinGeckoProvider(HttpFetcher fetcher, Clock clock, long retryPauseMillis) {
        this.fetcher = fetcher;
        this.clock = clock;
        this.retryPauseMillis = retryPauseMillis;
    }

    @Override
    public List<Quote> getQuotes(AssetCategory category, List<Asset> assets) throws IOException {
        String ids = assets.stream().map(Asset::apiId).collect(Collectors.joining(","));
        String url = "https://api.coingecko.com/api/v3/simple/price?ids=" + ids
                + "&vs_currencies=usd&include_24hr_change=true";
        JsonObject root;
        try {
            root = fetchBatch(url);
        } catch (RuntimeException e) {
            throw new IOException("Bad CoinGecko response", e);
        }
        List<Quote> quotes = new ArrayList<>();
        for (Asset asset : assets) {
            try {
                Quote q = parse(asset, root.getAsJsonObject(asset.apiId()));
                if (q != null) {
                    quotes.add(q);
                }
            } catch (RuntimeException e) {
                // this asset failed; others may still be usable
            }
        }
        if (quotes.isEmpty() && !assets.isEmpty()) {
            throw new IOException("CoinGecko returned no usable quotes");
        }
        return quotes;
    }

    /** One attempt, then one retry after a short pause if the call or the parse failed. */
    private JsonObject fetchBatch(String url) throws IOException {
        try {
            return JsonParser.parseString(fetcher.get(url)).getAsJsonObject();
        } catch (IOException | RuntimeException first) {
            try {
                Thread.sleep(retryPauseMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted");
            }
            return JsonParser.parseString(fetcher.get(url)).getAsJsonObject();
        }
    }

    private Quote parse(Asset asset, JsonObject o) {
        if (o == null) {
            return null;
        }
        JsonElement p = o.get("usd");
        if (p == null || p.isJsonNull()) {
            return null;
        }
        BigDecimal price = p.getAsBigDecimal();
        if (price.signum() <= 0) {
            return null;
        }
        if (price.scale() > 8) {
            price = price.setScale(8, RoundingMode.HALF_UP);
        }
        JsonElement c = o.get("usd_24h_change");
        BigDecimal pct = c == null || c.isJsonNull() ? BigDecimal.ZERO : c.getAsBigDecimal();
        BigDecimal divisor = BigDecimal.ONE.add(pct.divide(HUNDRED, MathContext.DECIMAL64));
        BigDecimal rawChange = price.subtract(price.divide(divisor, MathContext.DECIMAL64));
        // Keep the change at the price's precision: a sub-$1 coin moves by fractions of a cent.
        BigDecimal change = price.compareTo(BigDecimal.ONE) >= 0
                ? rawChange.setScale(2, RoundingMode.HALF_UP)
                : Money.roundPrice(rawChange);
        return new Quote(asset, price, change, pct.setScale(2, RoundingMode.HALF_UP),
                Instant.now(clock), PriceSource.LIVE);
    }
}
