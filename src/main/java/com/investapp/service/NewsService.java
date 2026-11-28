package com.investapp.service;

import com.investapp.api.NewsProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.model.NewsItem;
import com.investapp.model.PriceSource;
import java.io.IOException;
import java.util.List;

public class NewsService {

    private final NewsProvider provider;
    private final SnapshotStore snapshot;

    public NewsService(NewsProvider provider, SnapshotStore snapshot) {
        this.provider = provider;
        this.snapshot = snapshot;
    }

    public NewsResult latest() {
        try {
            List<NewsItem> items = provider.latest();
            if (items != null && !items.isEmpty()) {
                return new NewsResult(List.copyOf(items), PriceSource.LIVE);
            }
        } catch (IOException | RuntimeException e) {
            // fall through to snapshot
        }
        return new NewsResult(snapshot.news(), PriceSource.SNAPSHOT);
    }
}
