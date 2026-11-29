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
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Market news from Finnhub. The "general" feed mixes world politics with markets, so {@link #latest()} keeps only
 * items that mention a finance term, unless too few do (then the tab would look empty, so the feed is shown as is).
 */
public class FinnhubNewsProvider implements NewsProvider {
    static final int MAX_ITEMS = 20;
    /** Below this many finance items the unfiltered feed is shown instead. */
    static final int MIN_FINANCE_ITEMS = 5;

    private static final List<String> FINANCE_TERMS = List.of(
            "market", "markets", "stock", "stocks", "shares", "equities", "index", "Nasdaq", "Dow", "S&P", "Fed",
            "rate", "rates", "inflation", "earnings", "revenue", "profit", "oil", "gold", "silver", "commodity",
            "commodities", "bond", "bonds", "yield", "Treasury", "dollar", "currency", "bitcoin", "crypto", "ETF",
            "IPO", "investor", "investors", "bank", "banks", "economy", "GDP", "tariff", "tariffs");
    /** Whole words, case-insensitive; letters or digits on either side mean it's part of another word. */
    private static final Pattern FINANCE = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:" + FINANCE_TERMS.stream().map(Pattern::quote).collect(Collectors.joining("|"))
                    + ")(?![\\p{L}\\p{N}])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final HttpFetcher fetcher;
    private final String apiKey;

    public FinnhubNewsProvider(HttpFetcher fetcher, String apiKey) {
        this.fetcher = fetcher;
        this.apiKey = apiKey;
    }

    /** Up to 20 finance headlines from the general feed (or the plain feed if fewer than 5 are about finance). */
    @Override
    public List<NewsItem> latest() throws IOException {
        return financeFocused(fetch("general"));
    }

    /** Every item of one Finnhub news category ("general", "forex", "crypto", "merger"), unfiltered. */
    public List<NewsItem> fetch(String category) throws IOException {
        String body = fetcher.get("https://finnhub.io/api/v1/news?category=" + category + "&token=" + apiKey);
        List<NewsItem> items = new ArrayList<>();
        try {
            JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
            for (JsonElement e : arr) {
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

    /** True when the headline or summary mentions a finance term as a whole word. */
    public static boolean isFinance(NewsItem item) {
        return FINANCE.matcher(item.headline()).find() || FINANCE.matcher(item.summary()).find();
    }

    /** The finance items (capped at 20), or the first 20 of all items when fewer than 5 are about finance. */
    static List<NewsItem> financeFocused(List<NewsItem> items) {
        List<NewsItem> finance = items.stream().filter(FinnhubNewsProvider::isFinance).toList();
        Stream<NewsItem> chosen = finance.size() >= MIN_FINANCE_ITEMS ? finance.stream() : items.stream();
        return chosen.limit(MAX_ITEMS).toList();
    }

    private static String str(JsonObject o, String f) {
        JsonElement e = o.get(f);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
