package com.investapp.model;

import java.math.BigDecimal;
import java.time.Instant;

public record Quote(
        Asset asset,
        BigDecimal price,
        BigDecimal change,
        BigDecimal changePercent,
        Instant asOf,
        PriceSource source) {}
