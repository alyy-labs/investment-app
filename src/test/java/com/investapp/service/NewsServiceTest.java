package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.api.SnapshotStore;
import com.investapp.model.NewsItem;
import com.investapp.model.PriceSource;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class NewsServiceTest {

    @Test
    void providerFailureFallsBackToSnapshot() {
        NewsService svc = new NewsService(() -> { throw new IOException("down"); }, SnapshotStore.loadDefault());
        NewsResult r = svc.latest();
        assertEquals(PriceSource.SNAPSHOT, r.source());
        assertTrue(r.items().size() >= 10);
    }

    @Test
    void emptyProviderResultFallsBackToSnapshot() {
        NewsService svc = new NewsService(() -> List.of(), SnapshotStore.loadDefault());
        assertEquals(PriceSource.SNAPSHOT, svc.latest().source());
    }

    @Test
    void liveNewsReturnedWhenAvailable() {
        NewsItem item = new NewsItem("h", "s", Instant.parse("2026-11-29T00:00:00Z"), "sum", "u");
        NewsResult r = new NewsService(() -> List.of(item), SnapshotStore.loadDefault()).latest();
        assertEquals(PriceSource.LIVE, r.source());
        assertEquals(List.of(item), r.items());
    }
}
