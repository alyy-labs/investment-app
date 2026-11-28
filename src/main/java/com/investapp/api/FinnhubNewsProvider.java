package com.investapp.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.investapp.model.NewsItem;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class FinnhubNewsProvider implements NewsProvider {
    private static final int MAX_ITEMS = 20;
    private final HttpFetcher fetcher;
    private final String apiKey;

    public FinnhubNewsProvider(HttpFetcher fetcher, String apiKey) {
        this.fetcher = fetcher;
        this.apiKey = apiKey;
    }

    @Override
    public List<NewsItem> latest() throws IOException {
        String body = fetcher.get("https://finnhub.io/api/v1/news?category=general&token=" + apiKey);
        List<NewsItem> items = new ArrayList<>();
        try {
            JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
            for (JsonElement e : arr) {
                if (items.size() >= MAX_ITEMS) {
                    break;
                }
                JsonObject o = e.getAsJsonObject();
                items.add(new NewsItem(str(o, "headline"), str(o, "source"),
                        Instant.ofEpochSecond(o.get("datetime").getAsLong()),
                        str(o, "summary"), str(o, "url")));
            }
        } catch (RuntimeException ex) {
            throw new IOException("Bad Finnhub news response", ex);
        }
        return items;
    }

    private static String str(JsonObject o, String f) {
        JsonElement e = o.get(f);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
