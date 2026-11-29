package com.investapp.service;

import com.investapp.dao.AccountStore;
import com.investapp.dao.HistoryDao;
import com.investapp.model.BalanceChange;
import com.investapp.model.FundTransfer;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.model.TransferType;
import com.investapp.util.Money;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Deposits, withdrawals and transfer history. */
public class FundsService {
    private static final BigDecimal MAX_DEPOSIT = new BigDecimal("1000000.00");

    private final AccountStore accounts;
    private final HistoryDao history;

    public FundsService(AccountStore accounts, HistoryDao history) {
        this.accounts = accounts;
        this.history = history;
    }

    public FundTransfer deposit(long userId, BigDecimal amount) {
        BigDecimal value = positive(amount);
        if (value.compareTo(MAX_DEPOSIT) > 0) {
            throw new ValidationException("Maximum deposit is $1,000,000.00");
        }
        return accounts.withLockedAccount(userId, account -> {
            BigDecimal after = Money.cents(account.balance().add(value));
            account.setBalance(after);
            return account.insertTransfer(new FundTransfer(0, userId, TransferType.DEPOSIT, value, after, null));
        });
    }

    public FundTransfer withdraw(long userId, BigDecimal amount) {
        BigDecimal value = positive(amount);
        return accounts.withLockedAccount(userId, account -> {
            BigDecimal balance = account.balance();
            if (value.compareTo(balance) > 0) {
                throw new ValidationException("Insufficient balance");
            }
            BigDecimal after = Money.cents(balance.subtract(value));
            account.setBalance(after);
            return account.insertTransfer(new FundTransfer(0, userId, TransferType.WITHDRAWAL, value, after, null));
        });
    }

    /** Newest first. */
    public List<FundTransfer> history(long userId) {
        return history.transfersFor(userId);
    }

    /**
     * Every change to the balance (transfers and trades), newest first. Timestamps only have one-second resolution,
     * so rows sharing a timestamp are put in the order that chains the balances: starting from the balance before
     * that second, the next row is the one whose {@code balanceAfter - amount} equals the running balance. If no row
     * chains (e.g. data edited by hand), the rest of the group falls back to id order within each source.
     */
    public List<BalanceChange> balanceHistory(long userId) {
        List<BalanceChange> oldestFirst = new ArrayList<>();
        // Within a source, ids are in insertion order; the stable sort below keeps that order for equal timestamps.
        List<FundTransfer> transfers = new ArrayList<>(history.transfersFor(userId));
        transfers.sort(Comparator.comparingLong(FundTransfer::id));
        for (FundTransfer t : transfers) {
            boolean in = t.type() == TransferType.DEPOSIT;
            oldestFirst.add(new BalanceChange(t.createdAt(), in ? "Deposit" : "Withdrawal",
                    in ? t.amount() : t.amount().negate(), t.balanceAfter()));
        }
        List<Trade> trades = new ArrayList<>(history.tradesFor(userId));
        trades.sort(Comparator.comparingLong(Trade::id));
        for (Trade t : trades) {
            boolean buy = t.side() == TradeSide.BUY;
            String qty = t.quantity().stripTrailingZeros().toPlainString();
            oldestFirst.add(new BalanceChange(t.createdAt(), (buy ? "Buy " : "Sell ") + qty + " " + t.symbol(),
                    buy ? t.total().negate() : t.total(), t.balanceAfter()));
        }
        oldestFirst.sort(Comparator.comparing(BalanceChange::at, Comparator.nullsLast(Comparator.naturalOrder())));

        List<BalanceChange> ordered = new ArrayList<>(oldestFirst.size());
        BigDecimal running = BigDecimal.ZERO; // every account starts at $0.00
        int i = 0;
        while (i < oldestFirst.size()) {
            LocalDateTime at = oldestFirst.get(i).at();
            int end = i;
            while (end < oldestFirst.size() && Objects.equals(oldestFirst.get(end).at(), at)) {
                end++;
            }
            List<BalanceChange> group = new ArrayList<>(oldestFirst.subList(i, end));
            while (!group.isEmpty()) {
                BalanceChange next = group.get(0);
                for (BalanceChange c : group) {
                    if (c.balanceAfter().subtract(c.amount()).compareTo(running) == 0) {
                        next = c;
                        break;
                    }
                }
                group.remove(next);
                ordered.add(next);
                running = next.balanceAfter();
            }
            i = end;
        }
        Collections.reverse(ordered);
        return ordered;
    }

    private static BigDecimal positive(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : Money.cents(amount);
        if (value.signum() <= 0) {
            throw new ValidationException("Amount must be greater than zero");
        }
        return value;
    }
}
