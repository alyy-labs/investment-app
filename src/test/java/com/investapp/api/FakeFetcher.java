package com.investapp.api;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Maps a URL substring to a sample file; unknown URLs throw IOException. */
final class FakeFetcher implements HttpFetcher {
    private final Map<String, String> routes = new LinkedHashMap<>();
    final List<String> requested = new ArrayList<>();

    FakeFetcher on(String urlPart, String sampleFile) {
        try (InputStream in = FakeFetcher.class.getResourceAsStream("/samples/" + sampleFile)) {
            routes.put(urlPart, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return this;
    }

    @Override
    public String get(String url) throws IOException {
        requested.add(url);
        for (Map.Entry<String, String> e : routes.entrySet()) {
            if (url.contains(e.getKey())) {
                return e.getValue();
            }
        }
        throw new IOException("no route for " + url);
    }
}
