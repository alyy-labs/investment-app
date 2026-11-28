package com.investapp.model;

import java.math.BigDecimal;

public record HoldingValuation(
        Holding holding,
        Quote quote,
        BigDecimal value,
        BigDecimal pnl,
        BigDecimal pnlPercent) {}
