package com.investapp.model;

import java.time.Instant;

public record NewsItem(
        String headline, String source, Instant publishedAt, String summary, String url) {}
