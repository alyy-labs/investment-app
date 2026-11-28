package com.investapp.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.investapp.model.Asset;
import com.investapp.model.NewsItem;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Bundled offline price/news snapshot used when live data is unavailable. */
public final class SnapshotStore {

    private final LocalDate takenOn;
    private final Instant asOf;
    private final Map<String, BigDecimal[]> prices = new HashMap<>();
    private final List<NewsItem> news = new ArrayList<>();

    private SnapshotStore(JsonObject root) {
        this.takenOn = LocalDate.parse(root.get("takenOn").getAsString());
        this.asOf = takenOn.atStartOfDay(ZoneOffset.UTC).toInstant();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("quotes").entrySet()) {
            JsonObject q = e.getValue().getAsJsonObject();
            prices.put(e.getKey(), new BigDecimal[] {
                new BigDecimal(q.get("price").getAsString()),
                new BigDecimal(q.get("change").getAsString()),
                new BigDecimal(q.get("changePercent").getAsString())
            });
        }
        JsonArray items = root.getAsJsonArray("news");
        for (JsonElement el : items) {
            JsonObject n = el.getAsJsonObject();
            news.add(new NewsItem(
                    n.get("headline").getAsString(),
                    n.get("source").getAsString(),
                    Instant.parse(n.get("publishedAt").getAsString()),
                    n.get("summary").getAsString(),
                    n.get("url").getAsString()));
        }
    }

    public static SnapshotStore loadDefault() {
        try (InputStream in = SnapshotStore.class.getResourceAsStream("/snapshot.json")) {
            if (in == null) {
                throw new IllegalStateException("snapshot.json missing from classpath");
            }
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return new SnapshotStore(JsonParser.parseReader(r).getAsJsonObject());
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read snapshot.json", e);
        }
    }

    public Optional<Quote> quote(Asset asset) {
        BigDecimal[] p = prices.get(asset.symbol());
        if (p == null) {
            return Optional.empty();
        }
        return Optional.of(new Quote(asset, p[0], p[1], p[2], asOf, PriceSource.SNAPSHOT));
    }

    public List<NewsItem> news() {
        return List.copyOf(news);
    }

    public LocalDate takenOn() {
        return takenOn;
    }
}
