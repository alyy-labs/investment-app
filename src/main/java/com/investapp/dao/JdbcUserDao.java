package com.investapp.dao;

import com.investapp.model.User;
import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.util.Optional;

public class JdbcUserDao implements UserDao {
    private static final String COLUMNS = "id, username, full_name, password_hash, password_salt, balance";

    private final Database db;

    public JdbcUserDao(Database db) {
        this.db = db;
    }

    @Override
    public Optional<UserRecord> findByUsername(String username) {
        try (Connection c = db.connect();
                PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM users WHERE username = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(record(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<User> findById(long id) {
        try (Connection c = db.connect();
                PreparedStatement ps = c.prepareStatement("SELECT " + COLUMNS + " FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(record(rs).user()) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }

    @Override
    public User insert(String username, String fullName, String hash, String salt) {
        String sql = "INSERT INTO users (username, full_name, password_hash, password_salt, balance) "
                + "VALUES (?, ?, ?, ?, 0.00)";
        try (Connection c = db.connect();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, username);
            ps.setString(2, fullName);
            ps.setString(3, hash);
            ps.setString(4, salt);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new User(keys.getLong(1), username, fullName, new BigDecimal("0.00"));
            }
        } catch (SQLIntegrityConstraintViolationException e) {
            throw new ValidationException("Username already taken");
        } catch (SQLException e) {
            throw new IllegalStateException("Database error: " + e.getMessage(), e);
        }
    }

    private static UserRecord record(ResultSet rs) throws SQLException {
        User user = new User(rs.getLong("id"), rs.getString("username"), rs.getString("full_name"),
                rs.getBigDecimal("balance"));
        return new UserRecord(user, rs.getString("password_hash"), rs.getString("password_salt"));
    }
}
