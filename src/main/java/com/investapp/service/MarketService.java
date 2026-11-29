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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Quote source with a 60 s per-category cache, snapshot fallback and price observers. */
public class MarketService {

    static final Duration TTL = Duration.ofSeconds(60);

    private record CacheEntry(Instant fetchedAt, List<Quote> quotes) {}

    private final Map<AssetCategory, MarketDataProvider> providers;
    private final SnapshotStore snapshot;
    private final Clock clock;
    private final Map<AssetCategory, CacheEntry> categoryCache = new EnumMap<>(AssetCategory.class);
    private final Map<String, Quote> symbolCache = new ConcurrentHashMap<>();
    private final Object lock = new Object();
    private final List<PriceListener> listeners = new CopyOnWriteArrayList<>();

    public MarketService(Map<AssetCategory, MarketDataProvider> providers, SnapshotStore snapshot, Clock clock) {
        this.providers = Map.copyOf(providers);
        this.snapshot = snapshot;
        this.clock = clock;
    }

    public void addListener(PriceListener listener) {
        listeners.add(listener);
    }

    /** Stops notifying {@code listener}. Screens call this when they close so listeners don't pile up. */
    public void removeListener(PriceListener listener) {
        listeners.remove(listener);
    }

    /** The day the offline snapshot was taken, for the "Offline data" status text. */
    public LocalDate snapshotTakenOn() {
        return snapshot.takenOn();
    }

    public List<Quote> quotes(AssetCategory category, boolean forceRefresh) {
        List<Quote> result;
        synchronized (lock) {
            Instant now = clock.instant();
            CacheEntry entry = categoryCache.get(category);
            if (!forceRefresh && entry != null && Duration.between(entry.fetchedAt(), now).compareTo(TTL) < 0) {
                return entry.quotes();
            }
            result = fetch(category);
            categoryCache.put(category, new CacheEntry(now, result));
            for (Quote q : result) {
                symbolCache.put(q.asset().symbol(), q);
            }
        }
        notifyListeners(category, result);
        return result;
    }

    public Quote freshQuote(Asset asset) {
        Quote quote = null;
        List<Quote> toNotify;
        synchronized (lock) {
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
            CacheEntry entry = categoryCache.get(asset.category());
            if (entry == null) {
                toNotify = List.of(quote);
            } else {
                List<Quote> patched = new ArrayList<>(entry.quotes());
                for (int i = 0; i < patched.size(); i++) {
                    if (patched.get(i).asset().symbol().equals(asset.symbol())) {
                        patched.set(i, quote);
                    }
                }
                toNotify = List.copyOf(patched);
                categoryCache.put(asset.category(), new CacheEntry(entry.fetchedAt(), toNotify));
            }
        }
        notifyListeners(asset.category(), toNotify);
        return quote;
    }

    public Optional<Quote> cached(String symbol) {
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
