package com.investapp.dao;

import com.investapp.model.AssetCategory;
import com.investapp.model.FundTransfer;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.model.TransferType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class JdbcHistoryDao implements HistoryDao {
    private final Database db;

    public JdbcHistoryDao(Database db) {
        this.db = db;
    }

    @Override
    public List<Trade> tradesFor(long userId) {
        String sql = "SELECT id, user_id, symbol, asset_name, category, side, quantity, unit_price, total, "
                + "balance_after, created_at FROM transactions WHERE user_id = ? ORDER BY id ASC";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<Trade> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new Trade(rs.getLong("id"), rs.getLong("user_id"), rs.getString("symbol"),
                            rs.getString("asset_name"), AssetCategory.valueOf(rs.getString("category")),
                            TradeSide.valueOf(rs.getString("side")), rs.getBigDecimal("quantity"),
                            rs.getBigDecimal("unit_price"), rs.getBigDecimal("total"),
                            rs.getBigDecimal("balance_after"), rs.getTimestamp("created_at").toLocalDateTime()));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }

    @Override
    public List<FundTransfer> transfersFor(long userId) {
        String sql = "SELECT id, user_id, type, amount, balance_after, created_at FROM fund_transfers "
                + "WHERE user_id = ? ORDER BY id DESC";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                List<FundTransfer> out = new ArrayList<>();
                while (rs.next()) {
                    out.add(new FundTransfer(rs.getLong("id"), rs.getLong("user_id"),
                            TransferType.valueOf(rs.getString("type")), rs.getBigDecimal("amount"),
                            rs.getBigDecimal("balance_after"), rs.getTimestamp("created_at").toLocalDateTime()));
                }
                return out;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }
}
