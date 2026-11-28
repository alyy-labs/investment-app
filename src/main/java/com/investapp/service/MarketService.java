package com.investapp.service;

import com.investapp.api.MarketDataProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/** Quote source with a 60 s per-category cache, snapshot fallback and price observers. */
public class MarketService {

    static final Duration TTL = Duration.ofSeconds(60);

    private record CacheEntry(Instant fetchedAt, List<Quote> quotes) {}

    private final Map<AssetCategory, MarketDataProvider> providers;
    private final SnapshotStore snapshot;
    private final Clock clock;
    private final Map<AssetCategory, CacheEntry> categoryCache = new EnumMap<>(AssetCategory.class);
    private final Map<String, Quote> symbolCache = new HashMap<>();
    private final List<PriceListener> listeners = new CopyOnWriteArrayList<>();

    public MarketService(Map<AssetCategory, MarketDataProvider> providers, SnapshotStore snapshot, Clock clock) {
        this.providers = Map.copyOf(providers);
        this.snapshot = snapshot;
        this.clock = clock;
    }

    public void addListener(PriceListener listener) {
        listeners.add(listener);
    }

    public synchronized List<Quote> quotes(AssetCategory category, boolean forceRefresh) {
        Instant now = clock.instant();
        CacheEntry entry = categoryCache.get(category);
        List<Quote> result;
        if (!forceRefresh && entry != null && Duration.between(entry.fetchedAt(), now).compareTo(TTL) < 0) {
            result = entry.quotes();
        } else {
            result = fetch(category);
            categoryCache.put(category, new CacheEntry(now, result));
            for (Quote q : result) {
                symbolCache.put(q.asset().symbol(), q);
            }
        }
        notifyListeners(category, result);
        return result;
    }

    public synchronized Quote freshQuote(Asset asset) {
        Quote quote = null;
        MarketDataProvider provider = providers.get(asset.category());
        if (provider != null) {
            try {
                quote = findFor(provider.getQuotes(asset.category(), List.of(asset)), asset);
            } catch (IOException | RuntimeException e) {
                // fall back to snapshot
            }
        }
        if (quote == null) {
            quote = snapshotQuote(asset);
        }
        symbolCache.put(asset.symbol(), quote);
        return quote;
    }

    public synchronized Optional<Quote> cached(String symbol) {
        return Optional.ofNullable(symbolCache.get(symbol));
    }

    private List<Quote> fetch(AssetCategory category) {
        List<Asset> assets = Assets.of(category);
        List<Quote> live = List.of();
        MarketDataProvider provider = providers.get(category);
        if (provider != null) {
            try {
                List<Quote> got = provider.getQuotes(category, assets);
                if (got != null) {
                    live = got;
                }
            } catch (IOException | RuntimeException e) {
                // fall back to snapshot for every asset
            }
        }
        List<Quote> out = new ArrayList<>(assets.size());
        for (Asset a : assets) {
            Quote q = findFor(live, a);
            out.add(q != null ? q : snapshotQuote(a));
        }
        return List.copyOf(out);
    }

    private static Quote findFor(List<Quote> quotes, Asset asset) {
        for (Quote q : quotes) {
            if (q.asset().symbol().equals(asset.symbol())) {
                return q;
            }
        }
        return null;
    }

    private Quote snapshotQuote(Asset asset) {
        return snapshot.quote(asset).orElseThrow(
                () -> new IllegalStateException("No snapshot quote for " + asset.symbol()));
    }

    private void notifyListeners(AssetCategory category, List<Quote> quotes) {
        for (PriceListener l : listeners) {
            try {
                l.pricesUpdated(category, quotes);
            } catch (RuntimeException e) {
                // a faulty listener must not break quote delivery
            }
        }
    }
}
