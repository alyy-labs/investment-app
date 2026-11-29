package com.investapp.api;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Plain GET over java.net.http. Request URLs carry the API key, so no exception thrown from here mentions the URL:
 * messages are short and fixed, the URL is never attached, and an underlying error is reduced to its type and a
 * redacted message rather than kept as a cause.
 */
public class JdkHttpFetcher implements HttpFetcher {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    @Override
    public String get(String url) throws IOException {
        HttpRequest req;
        try {
            req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("User-Agent", "InvestmentTracker/1.0")
                    .GET()
                    .build();
        } catch (IllegalArgumentException e) {
            throw new IOException("Bad URL"); // the cause's message would quote the URL
        }
        HttpResponse<String> resp;
        try {
            resp = client.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted");
        } catch (IOException e) {
            throw new IOException(e.getClass().getSimpleName() + redact(e.getMessage() == null ? "" : ": "
                    + e.getMessage()));
        }
        if (resp.statusCode() != 200) {
            throw new IOException("HTTP " + resp.statusCode());
        }
        return resp.body();
    }

    /** Replaces any {@code token=...} query value with {@code token=***}. */
    static String redact(String text) {
        return text == null ? null : text.replaceAll("(?i)(token=)[^&\\s\"']*", "$1***");
    }
}
