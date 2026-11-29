package com.investapp.tools;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.investapp.api.CoinGeckoProvider;
import com.investapp.api.FinnhubNewsProvider;
import com.investapp.api.FinnhubProvider;
import com.investapp.api.HttpFetcher;
import com.investapp.api.JdkHttpFetcher;
import com.investapp.api.MarketDataProvider;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.NewsItem;
import com.investapp.model.Quote;
import com.investapp.util.AppConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dev-only tool (test scope, never shipped) that refreshes src/main/resources/snapshot.json from live data, so the
 * offline fallback shows realistic prices and headlines. It reads config.properties from the working directory and
 * calls the same providers the app uses. An asset (or the news list) that can't be fetched keeps its old entry.
 *
 * <pre>
 * ./mvnw -q test-compile exec:java -Dexec.mainClass=com.investapp.tools.SnapshotGenerator -Dexec.classpathScope=test
 * </pre>
 *
 * Add {@code -Dexec.args=--news-only} to refresh only the headlines and keep the prices and their date.
 *
 * Output never includes the API key: failures print only the exception's own message, not its cause.
 */
public final class SnapshotGenerator {
    private static final Path SNAPSHOT = Path.of("src/main/resources/snapshot.json");
    private static final int NEWS_ITEMS = 10;

    private SnapshotGenerator() {}

    public static void main(String[] args) throws IOException {
        boolean newsOnly = List.of(args).contains("--news-only");
        Path out = List.of(args).stream().filter(x -> !x.startsWith("--")).findFirst().map(Path::of).orElse(SNAPSHOT);
        AppConfig config = AppConfig.load(Path.of("config.properties"));
        HttpFetcher http = new JdkHttpFetcher();
        Clock clock = Clock.systemDefaultZone();
        MarketDataProvider finnhub = new FinnhubProvider(http, config.finnhubKey(), clock);
        MarketDataProvider coinGecko = new CoinGeckoProvider(http, clock);

        JsonObject old = JsonParser.parseString(Files.readString(out, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject oldQuotes = old.getAsJsonObject("quotes");

        JsonObject quotes = new JsonObject();
        int live = 0;
        List<String> kept = new ArrayList<>();
        for (AssetCategory category : newsOnly ? new AssetCategory[0] : AssetCategory.values()) {
            List<Asset> assets = Assets.of(category);
            List<Quote> fetched = List.of();
            try {
                fetched = (category == AssetCategory.CRYPTO ? coinGecko : finnhub).getQuotes(category, assets);
            } catch (IOException | RuntimeException e) {
                System.out.println(category + ": live call failed (" + e.getMessage() + "), keeping old entries");
            }
            for (Asset asset : assets) {
                Quote q = fetched.stream().filter(x -> x.asset().symbol().equals(asset.symbol())).findFirst()
                        .orElse(null);
                if (q != null) {
                    quotes.add(asset.symbol(), entry(q));
                    live++;
                } else if (oldQuotes.has(asset.symbol())) {
                    quotes.add(asset.symbol(), oldQuotes.get(asset.symbol()));
                    kept.add(asset.symbol());
                } else {
                    throw new IllegalStateException(asset.symbol() + " has no live price and no old entry");
                }
            }
        }

        JsonArray news = old.getAsJsonArray("news");
        List<NewsItem> chosen = chooseNews(new FinnhubNewsProvider(http, config.finnhubKey()));
        if (chosen.size() >= NEWS_ITEMS) {
            news = new JsonArray();
            for (NewsItem n : chosen) {
                news.add(entry(n));
            }
        } else {
            System.out.println("news: only " + chosen.size() + " live items, keeping old news");
        }

        JsonObject root = new JsonObject();
        // --news-only keeps the existing prices and their date; otherwise both are replaced.
        root.addProperty("takenOn", newsOnly ? old.get("takenOn").getAsString() : LocalDate.now(clock).toString());
        root.add("quotes", newsOnly ? oldQuotes : quotes);
        root.add("news", news);
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Files.writeString(out, gson.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        System.out.println("wrote " + out + ": " + live + " live quotes, kept " + kept.size() + " old "
                + kept + ", " + news.size() + " news items");
    }

    /**
     * Ten finance headlines (the same filter the app uses), newest first. If the general feed has fewer than ten,
     * the forex, crypto and merger feeds are added; if still short, the general feed tops it up unfiltered. Stories
     * with a summary of their own come before ones whose summary only repeats the headline.
     */
    private static List<NewsItem> chooseNews(FinnhubNewsProvider provider) {
        Map<String, NewsItem> finance = new LinkedHashMap<>();
        List<NewsItem> general = List.of();
        for (String category : List.of("general", "forex", "crypto", "merger")) {
            if (finance.size() >= NEWS_ITEMS && !category.equals("general")) {
                break;
            }
            try {
                List<NewsItem> items = provider.fetch(category);
                if (category.equals("general")) {
                    general = items;
                }
                long before = finance.size();
                items.stream().filter(n -> !n.headline().isBlank()).filter(FinnhubNewsProvider::isFinance)
                        .forEach(n -> finance.putIfAbsent(n.headline().strip(), n));
                System.out.println("news " + category + ": " + items.size() + " items, "
                        + (finance.size() - before) + " new finance items");
            } catch (IOException | RuntimeException e) {
                System.out.println("news " + category + ": live call failed (" + e.getMessage() + ")");
            }
        }
        List<NewsItem> pool = new ArrayList<>(finance.values());
        for (NewsItem n : general) {
            if (pool.size() >= NEWS_ITEMS) {
                break;
            }
            if (!n.headline().isBlank() && !finance.containsKey(n.headline().strip())) {
                pool.add(n); // not enough finance stories: top up from the general feed
            }
        }
        Comparator<NewsItem> ownSummaryFirst = Comparator.comparing(n -> repeatsHeadline(n) ? 1 : 0);
        List<NewsItem> chosen = pool.stream()
                .sorted(ownSummaryFirst.thenComparing(NewsItem::publishedAt, Comparator.reverseOrder()))
                .limit(NEWS_ITEMS)
                .sorted(Comparator.comparing(NewsItem::publishedAt).reversed())
                .toList();
        System.out.println("news: chose " + chosen.size() + " (" + chosen.stream()
                .filter(FinnhubNewsProvider::isFinance).count() + " finance, " + chosen.stream()
                .filter(n -> !repeatsHeadline(n)).count() + " with their own summary)");
        return chosen;
    }

    private static boolean repeatsHeadline(NewsItem n) {
        return letters(n.summary()).isEmpty() || letters(n.summary()).equals(letters(n.headline()));
    }

    private static String letters(String s) {
        return s.replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
    }

    private static JsonObject entry(Quote q) {
        JsonObject o = new JsonObject();
        o.addProperty("price", q.price().toPlainString());
        o.addProperty("change", q.change().toPlainString());
        o.addProperty("changePercent", q.changePercent().toPlainString());
        return o;
    }

    private static JsonObject entry(NewsItem n) {
        JsonObject o = new JsonObject();
        o.addProperty("headline", n.headline());
        o.addProperty("source", n.source());
        o.addProperty("publishedAt", n.publishedAt().toString());
        o.addProperty("summary", n.summary());
        o.addProperty("url", n.url());
        return o;
    }
}
