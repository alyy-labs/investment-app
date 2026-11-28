package com.investapp.service;

import com.investapp.dao.AccountStore;
import com.investapp.dao.HistoryDao;
import com.investapp.model.FundTransfer;
import com.investapp.model.TransferType;
import com.investapp.util.Money;
import java.math.BigDecimal;
import java.util.List;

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

    private static BigDecimal positive(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : Money.cents(amount);
        if (value.signum() <= 0) {
            throw new ValidationException("Amount must be greater than zero");
        }
        return value;
    }
}
