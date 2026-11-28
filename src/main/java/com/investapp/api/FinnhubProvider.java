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

public class FinnhubProvider implements MarketDataProvider {
    private final HttpFetcher fetcher;
    private final String apiKey;
    private final Clock clock;

    public FinnhubProvider(HttpFetcher fetcher, String apiKey, Clock clock) {
        this.fetcher = fetcher;
        this.apiKey = apiKey;
        this.clock = clock;
    }

    @Override
    public List<Quote> getQuotes(AssetCategory category, List<Asset> assets) throws IOException {
        List<Quote> quotes = new ArrayList<>();
        Exception last = null;
        for (Asset asset : assets) {
            try {
                Quote q = fetchOne(asset);
                if (q != null) {
                    quotes.add(q);
                }
            } catch (IOException | RuntimeException e) {
                last = e;
            }
        }
        if (quotes.isEmpty() && !assets.isEmpty()) {
            throw new IOException("Finnhub returned no usable quotes", last);
        }
        return quotes;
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
