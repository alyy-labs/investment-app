package com.investapp.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Trade(
        long id,
        long userId,
        String symbol,
        String assetName,
        AssetCategory category,
        TradeSide side,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal total,
        BigDecimal balanceAfter,
        LocalDateTime createdAt) {}
