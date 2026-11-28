package com.investapp.fakes;

import com.investapp.dao.*;
import com.investapp.model.*;
import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** Faithful in-memory fake of the DAO layer, shared by service tests. */
public class InMemoryStore implements UserDao, AccountStore, HistoryDao {
    private long nextUserId = 1;
    private long nextTradeId = 1;
    private long nextTransferId = 1;
    private final Map<Long, UserRecord> users = new LinkedHashMap<>();
    private final List<Trade> trades = new ArrayList<>();
    private final List<FundTransfer> transfers = new ArrayList<>();

    @Override
    public Optional<UserRecord> findByUsername(String username) {
        return users.values().stream().filter(r -> r.user().username().equals(username)).findFirst();
    }

    @Override
    public Optional<User> findById(long id) {
        return Optional.ofNullable(users.get(id)).map(UserRecord::user);
    }

    @Override
    public User insert(String username, String fullName, String hash, String salt) {
        if (findByUsername(username).isPresent()) {
            throw new ValidationException("Username already taken");
        }
        User u = new User(nextUserId++, username, fullName, new BigDecimal("0.00"));
        users.put(u.id(), new UserRecord(u, hash, salt));
        return u;
    }

    @Override
    public <T> T withLockedAccount(long userId, AccountWork<T> work) {
        if (!users.containsKey(userId)) {
            throw new ValidationException("User not found");
        }
        Map<Long, UserRecord> usersSnap = new LinkedHashMap<>(users);
        List<Trade> tradesSnap = new ArrayList<>(trades);
        List<FundTransfer> transfersSnap = new ArrayList<>(transfers);
        long tradeId = nextTradeId;
        long transferId = nextTransferId;
        try {
            return work.run(new Account(userId));
        } catch (RuntimeException | Error e) {
            users.clear();
            users.putAll(usersSnap);
            trades.clear();
            trades.addAll(tradesSnap);
            transfers.clear();
            transfers.addAll(transfersSnap);
            nextTradeId = tradeId;
            nextTransferId = transferId;
            throw e;
        }
    }

    @Override
    public List<Trade> tradesFor(long userId) {
        return trades.stream().filter(t -> t.userId() == userId)
                .sorted(Comparator.comparingLong(Trade::id)).toList();
    }

    @Override
    public List<FundTransfer> transfersFor(long userId) {
        return transfers.stream().filter(t -> t.userId() == userId)
                .sorted(Comparator.comparingLong(FundTransfer::id).reversed()).toList();
    }

    private final class Account implements LockedAccount {
        private final long userId;

        Account(long userId) {
            this.userId = userId;
        }

        @Override
        public BigDecimal balance() {
            return users.get(userId).user().balance();
        }

        @Override
        public BigDecimal ownedQuantity(String symbol) {
            BigDecimal sum = BigDecimal.ZERO;
            for (Trade t : trades) {
                if (t.userId() == userId && t.symbol().equals(symbol)) {
                    sum = t.side() == TradeSide.BUY ? sum.add(t.quantity()) : sum.subtract(t.quantity());
                }
            }
            return sum;
        }

        @Override
        public void setBalance(BigDecimal balance) {
            UserRecord r = users.get(userId);
            User u = r.user();
            users.put(userId, new UserRecord(
                    new User(u.id(), u.username(), u.fullName(), balance), r.passwordHash(), r.passwordSalt()));
        }

        @Override
        public Trade insertTrade(Trade d) {
            Trade saved = new Trade(nextTradeId++, d.userId(), d.symbol(), d.assetName(), d.category(), d.side(),
                    d.quantity(), d.unitPrice(), d.total(), d.balanceAfter(), LocalDateTime.now());
            trades.add(saved);
            return saved;
        }

        @Override
        public FundTransfer insertTransfer(FundTransfer d) {
            FundTransfer saved = new FundTransfer(nextTransferId++, d.userId(), d.type(), d.amount(),
                    d.balanceAfter(), LocalDateTime.now());
            transfers.add(saved);
            return saved;
        }
    }
}
