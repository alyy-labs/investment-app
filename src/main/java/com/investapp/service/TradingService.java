package com.investapp.service;

import com.investapp.dao.AccountStore;
import com.investapp.model.Asset;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.util.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Buys and sells assets at a supplied quote, atomically with the cash balance. */
public class TradingService {
    private static final BigDecimal MIN_TOTAL = new BigDecimal("0.01");

    private final AccountStore accounts;

    public TradingService(AccountStore accounts) {
        this.accounts = accounts;
    }

    public static BigDecimal totalFor(BigDecimal quantity, BigDecimal price) {
        return Money.cents(quantity.multiply(price));
    }

    public Trade buy(long userId, Asset asset, BigDecimal quantity, Quote quote) {
        Order order = order(asset, quantity, quote);
        return accounts.withLockedAccount(userId, account -> {
            BigDecimal balance = account.balance();
            if (order.total().compareTo(balance) > 0) {
                throw new ValidationException("Insufficient balance");
            }
            BigDecimal after = Money.cents(balance.subtract(order.total()));
            account.setBalance(after);
            return account.insertTrade(order.draft(userId, asset, TradeSide.BUY, after));
        });
    }

    public Trade sell(long userId, Asset asset, BigDecimal quantity, Quote quote) {
        Order order = order(asset, quantity, quote);
        return accounts.withLockedAccount(userId, account -> {
            BigDecimal owned = account.ownedQuantity(asset.symbol());
            if (owned.signum() <= 0) {
                throw new ValidationException("You don't own any " + asset.symbol());
            }
            if (order.quantity().compareTo(owned) > 0) {
                throw new ValidationException(
                        "You only own " + owned.stripTrailingZeros().toPlainString() + " " + asset.symbol());
            }
            BigDecimal after = Money.cents(account.balance().add(order.total()));
            account.setBalance(after);
            return account.insertTrade(order.draft(userId, asset, TradeSide.SELL, after));
        });
    }

    private static Order order(Asset asset, BigDecimal quantity, Quote quote) {
        if (!quote.asset().symbol().equals(asset.symbol())) {
            throw new IllegalArgumentException(
                    "Quote is for " + quote.asset().symbol() + " but order is for " + asset.symbol());
        }
        if (quantity == null || quantity.signum() <= 0) {
            throw new ValidationException("Quantity must be greater than zero");
        }
        BigDecimal qty = normalizeQuantity(quantity);
        if (qty.signum() <= 0) {
            throw new ValidationException("Quantity must be greater than zero");
        }
        BigDecimal total = totalFor(qty, quote.price());
        if (total.compareTo(MIN_TOTAL) < 0) {
            throw new ValidationException("Order total must be at least $0.01");
        }
        return new Order(qty, quote.price(), total);
    }

    /** Strips trailing zeros, caps at 8 decimals, and never uses a negative scale. */
    private static BigDecimal normalizeQuantity(BigDecimal quantity) {
        BigDecimal q = quantity.setScale(Math.min(quantity.scale(), 8), RoundingMode.HALF_UP).stripTrailingZeros();
        return q.scale() < 0 ? q.setScale(0) : q;
    }

    private record Order(BigDecimal quantity, BigDecimal unitPrice, BigDecimal total) {
        Trade draft(long userId, Asset asset, TradeSide side, BigDecimal balanceAfter) {
            return new Trade(0, userId, asset.symbol(), asset.name(), asset.category(), side,
                    quantity, unitPrice, total, balanceAfter, null);
        }
    }
}
