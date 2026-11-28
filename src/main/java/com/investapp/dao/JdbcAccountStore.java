package com.investapp.dao;

import com.investapp.model.FundTransfer;
import com.investapp.model.Trade;
import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;

public class JdbcAccountStore implements AccountStore {
    private final Database db;

    public JdbcAccountStore(Database db) {
        this.db = db;
    }

    @Override
    public <T> T withLockedAccount(long userId, AccountWork<T> work) {
        try (Connection c = db.connect()) {
            c.setAutoCommit(false);
            try {
                BigDecimal balance;
                try (PreparedStatement ps = c.prepareStatement("SELECT balance FROM users WHERE id = ? FOR UPDATE")) {
                    ps.setLong(1, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new ValidationException("User not found");
                        }
                        balance = rs.getBigDecimal(1);
                    }
                }
                T result = work.run(new Account(c, userId, balance));
                c.commit();
                return result;
            } catch (SQLException e) {
                rollbackQuietly(c, e);
                throw new IllegalStateException("Database error: " + e.getMessage(), e);
            } catch (RuntimeException | Error e) {
                rollbackQuietly(c, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }

    private static void rollbackQuietly(Connection c, Throwable cause) {
        try {
            c.rollback();
        } catch (SQLException rollbackError) {
            cause.addSuppressed(rollbackError);
        }
    }

    private static final class Account implements LockedAccount {
        private final Connection c;
        private final long userId;
        private BigDecimal balance;

        Account(Connection c, long userId, BigDecimal balance) {
            this.c = c;
            this.userId = userId;
            this.balance = balance;
        }

        @Override
        public BigDecimal balance() {
            return balance;
        }

        @Override
        public BigDecimal ownedQuantity(String symbol) {
            String sql = "SELECT COALESCE(SUM(CASE side WHEN 'BUY' THEN quantity ELSE -quantity END), 0) "
                    + "FROM transactions WHERE user_id = ? AND symbol = ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, userId);
                ps.setString(2, symbol);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getBigDecimal(1);
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Database error: " + e.getMessage(), e);
            }
        }

        @Override
        public void setBalance(BigDecimal newBalance) {
            try (PreparedStatement ps = c.prepareStatement("UPDATE users SET balance = ? WHERE id = ?")) {
                ps.setBigDecimal(1, newBalance);
                ps.setLong(2, userId);
                ps.executeUpdate();
                this.balance = newBalance;
            } catch (SQLException e) {
                throw new IllegalStateException("Database error: " + e.getMessage(), e);
            }
        }

        @Override
        public Trade insertTrade(Trade d) {
            String sql = "INSERT INTO transactions (user_id, symbol, asset_name, category, side, quantity, "
                    + "unit_price, total, balance_after) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, d.userId());
                ps.setString(2, d.symbol());
                ps.setString(3, d.assetName());
                ps.setString(4, d.category().name());
                ps.setString(5, d.side().name());
                ps.setBigDecimal(6, d.quantity());
                ps.setBigDecimal(7, d.unitPrice());
                ps.setBigDecimal(8, d.total());
                ps.setBigDecimal(9, d.balanceAfter());
                ps.executeUpdate();
                long id = generatedId(ps);
                return new Trade(id, d.userId(), d.symbol(), d.assetName(), d.category(), d.side(), d.quantity(),
                        d.unitPrice(), d.total(), d.balanceAfter(),
                        createdAt("SELECT created_at FROM transactions WHERE id = ?", id));
            } catch (SQLException e) {
                throw new IllegalStateException("Database error: " + e.getMessage(), e);
            }
        }

        @Override
        public FundTransfer insertTransfer(FundTransfer d) {
            String sql = "INSERT INTO fund_transfers (user_id, type, amount, balance_after) VALUES (?, ?, ?, ?)";
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, d.userId());
                ps.setString(2, d.type().name());
                ps.setBigDecimal(3, d.amount());
                ps.setBigDecimal(4, d.balanceAfter());
                ps.executeUpdate();
                long id = generatedId(ps);
                return new FundTransfer(id, d.userId(), d.type(), d.amount(), d.balanceAfter(),
                        createdAt("SELECT created_at FROM fund_transfers WHERE id = ?", id));
            } catch (SQLException e) {
                throw new IllegalStateException("Database error: " + e.getMessage(), e);
            }
        }

        private static long generatedId(PreparedStatement ps) throws SQLException {
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }

        private LocalDateTime createdAt(String sql, long id) throws SQLException {
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    return rs.getTimestamp(1).toLocalDateTime();
                }
            }
        }
    }
}
