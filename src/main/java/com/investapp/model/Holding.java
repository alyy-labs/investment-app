package com.investapp.model;

import java.math.BigDecimal;

public record Holding(
        String symbol,
        String name,
        AssetCategory category,
        BigDecimal quantity,
        BigDecimal averageCost) {}
