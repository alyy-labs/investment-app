package com.investapp.api;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Maps a URL substring to a sample file; unknown URLs throw IOException. Thread-safe, so providers may call it from
 * parallel threads. Can add per-call latency and fail the first N calls to a URL.
 */
final class FakeFetcher implements HttpFetcher {
    private final Map<String, String> routes = new LinkedHashMap<>();
    private final Map<String, AtomicInteger> failuresLeft = new LinkedHashMap<>();
    private volatile long latencyMillis;
    final List<String> requested = new CopyOnWriteArrayList<>();

    synchronized FakeFetcher on(String urlPart, String sampleFile) {
        try (InputStream in = FakeFetcher.class.getResourceAsStream("/samples/" + sampleFile)) {
            routes.put(urlPart, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return this;
    }

    /** Every get() sleeps this long before answering (or failing). */
    FakeFetcher latency(long millis) {
        this.latencyMillis = millis;
        return this;
    }

    /** The first {@code times} calls to a URL containing {@code urlPart} throw IOException. */
    synchronized FakeFetcher failFirst(String urlPart, int times) {
        failuresLeft.put(urlPart, new AtomicInteger(times));
        return this;
    }

    /** Number of requests whose URL contains the fragment. */
    long count(String urlPart) {
        return requested.stream().filter(u -> u.contains(urlPart)).count();
    }

    @Override
    public String get(String url) throws IOException {
        requested.add(url);
        long delay = latencyMillis;
        if (delay > 0) {
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted");
            }
        }
        String body = null;
        synchronized (this) {
            for (Map.Entry<String, AtomicInteger> e : failuresLeft.entrySet()) {
                if (url.contains(e.getKey()) && e.getValue().getAndDecrement() > 0) {
                    throw new IOException("scripted failure for " + e.getKey());
                }
            }
            for (Map.Entry<String, String> e : routes.entrySet()) {
                if (url.contains(e.getKey())) {
                    body = e.getValue();
                    break;
                }
            }
        }
        if (body == null) {
            throw new IOException("no route for " + url);
        }
        return body;
    }
}
