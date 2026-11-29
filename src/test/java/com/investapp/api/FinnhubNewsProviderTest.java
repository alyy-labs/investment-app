package com.investapp.api;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.model.NewsItem;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class FinnhubNewsProviderTest {
    @Test
    void parsesItems() throws IOException {
        FakeFetcher f = new FakeFetcher().on("/news", "finnhub-news.json");
        List<NewsItem> n = new FinnhubNewsProvider(f, "KEY").latest();
        assertEquals(2, n.size());
        assertEquals("Markets rally on rate hopes", n.get(0).headline());
        assertEquals("Reuters", n.get(0).source());
        assertEquals(Instant.ofEpochSecond(1764360000L), n.get(0).publishedAt());
        assertEquals("https://example.com/a", n.get(0).url());
        assertTrue(f.requested.get(0).contains("category=general&token=KEY"));
    }

    @Test
    void filteredToFinance() throws IOException {
        FakeFetcher f = new FakeFetcher().on("/news", "finnhub-news-mixed.json");
        List<NewsItem> n = new FinnhubNewsProvider(f, "KEY").latest();
        // Whole words only: "Fedora" is not "Fed", "Rated" is not "rate". "Revenue" counts in the summary.
        assertEquals(List.of(1, 3, 6, 8, 9, 10), ids(n));
    }

    @Test
    void fallsBackWhenTooFewMatch() throws IOException {
        FakeFetcher f = new FakeFetcher().on("/news", "finnhub-news-few-finance.json");
        List<NewsItem> n = new FinnhubNewsProvider(f, "KEY").latest();
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), ids(n)); // only 3 finance items: the whole feed, in order
    }

    @Test
    void keepsAtMostTwentyAfterFiltering() {
        List<NewsItem> many = new java.util.ArrayList<>();
        for (int i = 0; i < 30; i++) {
            many.add(new NewsItem("Stocks move " + i, "X", Instant.EPOCH, "", "https://example.com/" + i));
            many.add(new NewsItem("Weather " + i, "X", Instant.EPOCH, "", "https://example.com/w" + i));
        }
        List<NewsItem> n = FinnhubNewsProvider.financeFocused(many);
        assertEquals(20, n.size());
        assertTrue(n.stream().allMatch(FinnhubNewsProvider::isFinance));
    }

    @Test
    void otherCategoriesUseTheSameEndpoint() throws IOException {
        FakeFetcher f = new FakeFetcher().on("/news", "finnhub-news-mixed.json");
        assertEquals(11, new FinnhubNewsProvider(f, "KEY").fetch("forex").size());
        assertTrue(f.requested.get(0).contains("category=forex&token=KEY"));
    }

    private static List<Integer> ids(List<NewsItem> items) {
        return items.stream().map(i -> Integer.parseInt(i.url().substring(i.url().lastIndexOf('/') + 1))).toList();
    }
}
