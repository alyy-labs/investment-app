package com.investapp.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FundTransfer(
        long id,
        long userId,
        TransferType type,
        BigDecimal amount,
        BigDecimal balanceAfter,
        LocalDateTime createdAt) {}
