package com.investapp.service;

import com.investapp.dao.HistoryDao;
import com.investapp.model.Holding;
import com.investapp.model.HoldingValuation;
import com.investapp.model.PortfolioSummary;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.util.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Derives holdings (average-cost method), realised P&L and valuations from trade history. */
public class PortfolioService {
    private static final int COST_SCALE = 8;
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final HistoryDao history;

    public PortfolioService(HistoryDao history) {
        this.history = history;
    }

    public PortfolioSummary summarize(long userId) {
        return fromTrades(history.tradesFor(userId));
    }

    public static PortfolioSummary fromTrades(List<Trade> oldestFirst) {
        Map<String, Holding> open = new LinkedHashMap<>();
        BigDecimal realized = BigDecimal.ZERO;

        for (Trade t : oldestFirst) {
            Holding current = open.get(t.symbol());
            BigDecimal qty = current == null ? BigDecimal.ZERO : current.quantity();
            BigDecimal avg = current == null ? BigDecimal.ZERO : current.averageCost();

            if (t.side() == TradeSide.BUY) {
                BigDecimal newQty = qty.add(t.quantity());
                BigDecimal newAvg = qty.multiply(avg).add(t.quantity().multiply(t.unitPrice()))
                        .divide(newQty, COST_SCALE, RoundingMode.HALF_UP);
                open.put(t.symbol(), new Holding(t.symbol(), t.assetName(), t.category(), newQty, newAvg));
            } else {
                realized = realized.add(t.unitPrice().subtract(avg).multiply(t.quantity()));
                BigDecimal newQty = qty.subtract(t.quantity());
                if (newQty.signum() <= 0) {
                    open.remove(t.symbol());
                } else {
                    open.put(t.symbol(), new Holding(t.symbol(), t.assetName(), t.category(), newQty, avg));
                }
            }
        }

        List<Holding> holdings = new ArrayList<>(open.values());
        holdings.sort(Comparator.comparing(Holding::category).thenComparing(Holding::symbol));
        return new PortfolioSummary(List.copyOf(holdings), Money.cents(realized));
    }

    public static HoldingValuation value(Holding h, Quote q) {
        BigDecimal price = q.price();
        BigDecimal diff = price.subtract(h.averageCost());
        BigDecimal value = Money.cents(h.quantity().multiply(price));
        BigDecimal pnl = Money.cents(diff.multiply(h.quantity()));
        BigDecimal pct = h.averageCost().signum() == 0
                ? Money.cents(BigDecimal.ZERO)
                : diff.multiply(HUNDRED).divide(h.averageCost(), 2, RoundingMode.HALF_UP);
        return new HoldingValuation(h, q, value, pnl, pct);
    }
}
