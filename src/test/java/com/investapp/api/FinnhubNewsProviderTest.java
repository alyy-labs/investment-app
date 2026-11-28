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
}
