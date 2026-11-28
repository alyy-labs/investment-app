package com.investapp.model;

import java.math.BigDecimal;
import java.util.List;

public record PortfolioSummary(List<Holding> holdings, BigDecimal realizedPnl) {}
