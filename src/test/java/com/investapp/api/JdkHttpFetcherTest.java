package com.investapp.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import org.junit.jupiter.api.Test;

/** Request URLs carry the API key, so no failure may repeat the URL, in its message or its cause. */
class JdkHttpFetcherTest {
    private static final String SECRET = "SECRET123";

    @Test
    void badUrlDoesNotQuoteTheUrl() {
        IOException e = assertThrows(IOException.class,
                () -> new JdkHttpFetcher().get("https://finnhub.io/api v1/quote?symbol=AAPL&token=" + SECRET));
        assertEquals("Bad URL", e.getMessage());
        assertNull(e.getCause());
    }

    @Test
    void connectionFailureDoesNotQuoteTheUrl() {
        // Nothing listens on port 1 locally, so this fails fast without touching the internet.
        IOException e = assertThrows(IOException.class,
                () -> new JdkHttpFetcher().get("http://127.0.0.1:1/api/v1/quote?token=" + SECRET));
        assertFalse(String.valueOf(e.getMessage()).contains(SECRET), e.getMessage());
        assertNull(e.getCause());
    }

    @Test
    void redactsTokens() {
        assertEquals("GET https://finnhub.io/api/v1/news?category=general&token=*** failed",
                JdkHttpFetcher.redact("GET https://finnhub.io/api/v1/news?category=general&token=" + SECRET + " failed"));
        assertEquals("url?token=***&x=1", JdkHttpFetcher.redact("url?TOKEN=abc&x=1").replace("TOKEN", "token"));
        assertNull(JdkHttpFetcher.redact(null));
    }
}
