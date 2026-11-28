package com.investapp.dao;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.investapp.model.*;
import com.investapp.service.FundsService;
import com.investapp.service.TradingService;
import com.investapp.service.ValidationException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs against a real MySQL database named investapp_test; skipped when no connection can be made. */
class JdbcIntegrationTest {
    private static final String TEST_DB = "investapp_test";
    private static final Asset ASSET = new Asset("AAPL", "Apple", AssetCategory.STOCK, "aapl");

    private Database db;
    private JdbcUserDao users;
    private JdbcAccountStore accounts;
    private JdbcHistoryDao history;

    @BeforeEach
    void setUp() throws Exception {
        String base = System.getProperty("test.db.url", "jdbc:mysql://localhost:3306/");
        String user = System.getProperty("test.db.user", "root");
        String password = System.getProperty("test.db.password", "");
        Database admin = new Database(base, user, password);
        boolean reachable = true;
        try (Connection c = admin.connect()) {
            // connection works
        } catch (DatabaseUnavailableException e) {
            reachable = false;
        }
        assumeTrue(reachable, "MySQL not reachable with the supplied credentials: integration tests skipped");
        String schema = Files.readString(Path.of("db", "schema.sql"), StandardCharsets.UTF_8)
                .replace("investapp", TEST_DB);
        try (Connection c = admin.connect(); Statement st = c.createStatement()) {
            st.execute("DROP DATABASE IF EXISTS " + TEST_DB);
            for (String sql : schema.split(";")) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
        }
        db = new Database(base + TEST_DB, user, password);
        users = new JdbcUserDao(db);
        accounts = new JdbcAccountStore(db);
        history = new JdbcHistoryDao(db);
    }

    private static Quote quote(String price) {
        return new Quote(ASSET, new BigDecimal(price), BigDecimal.ZERO, BigDecimal.ZERO, null, PriceSource.SNAPSHOT);
    }

    @Test
    void insertUserAndFindByName() {
        User u = users.insert("ali", "Ali Khan", "hash", "salt");
        assertTrue(u.id() > 0);
        assertEquals(0, new BigDecimal("0.00").compareTo(u.balance()));
        UserRecord rec = users.findByUsername("ali").orElseThrow();
        assertEquals(u.id(), rec.user().id());
        assertEquals("Ali Khan", rec.user().fullName());
        assertEquals("hash", rec.passwordHash());
        assertEquals("salt", rec.passwordSalt());
        assertEquals(u.id(), users.findById(u.id()).orElseThrow().id());
        assertTrue(users.findByUsername("nobody").isEmpty());
        assertTrue(users.findById(9999).isEmpty());
    }

    @Test
    void duplicateUsernameIsValidationException() {
        users.insert("ali", "Ali", "h", "s");
        ValidationException e = assertThrows(ValidationException.class, () -> users.insert("ali", "Other", "h", "s"));
        assertEquals("Username already taken", e.getMessage());
    }

    @Test
    void usernamesAreCaseSensitive() {
        User lower = users.insert("ali", "Ali", "h", "s");
        User upper = users.insert("ALI", "Ali Upper", "h", "s");
        assertNotEquals(lower.id(), upper.id());
        assertEquals(upper.id(), users.findByUsername("ALI").orElseThrow().user().id());
        assertEquals(lower.id(), users.findByUsername("ali").orElseThrow().user().id());
        assertTrue(users.findByUsername("Ali").isEmpty());
    }

    @Test
    void depositPersistsBalanceAndTransferRow() {
        User u = users.insert("ali", "Ali", "h", "s");
        FundsService funds = new FundsService(accounts, history);
        FundTransfer t = funds.deposit(u.id(), new BigDecimal("250.50"));
        assertTrue(t.id() > 0);
        assertNotNull(t.createdAt());
        assertEquals(0, new BigDecimal("250.50").compareTo(users.findById(u.id()).orElseThrow().balance()));
        List<FundTransfer> list = history.transfersFor(u.id());
        assertEquals(1, list.size());
        assertEquals(TransferType.DEPOSIT, list.get(0).type());
        assertEquals(0, new BigDecimal("250.50").compareTo(list.get(0).amount()));
        assertEquals(0, new BigDecimal("250.50").compareTo(list.get(0).balanceAfter()));
    }

    @Test
    void transfersAreNewestFirst() {
        User u = users.insert("ali", "Ali", "h", "s");
        FundsService funds = new FundsService(accounts, history);
        funds.deposit(u.id(), new BigDecimal("10.00"));
        funds.withdraw(u.id(), new BigDecimal("4.00"));
        List<FundTransfer> list = history.transfersFor(u.id());
        assertEquals(TransferType.WITHDRAWAL, list.get(0).type());
        assertEquals(TransferType.DEPOSIT, list.get(1).type());
    }

    @Test
    void buyThenSellTracksOwnedQuantity() {
        User u = users.insert("ali", "Ali", "h", "s");
        new FundsService(accounts, history).deposit(u.id(), new BigDecimal("1000.00"));
        TradingService trading = new TradingService(accounts);
        trading.buy(u.id(), ASSET, new BigDecimal("3.5"), quote("100.00"));
        trading.sell(u.id(), ASSET, new BigDecimal("1.25"), quote("110.00"));
        BigDecimal owned = accounts.withLockedAccount(u.id(), a -> a.ownedQuantity("AAPL"));
        assertEquals(0, new BigDecimal("2.25").compareTo(owned));
        assertEquals(0, BigDecimal.ZERO.compareTo(accounts.withLockedAccount(u.id(), a -> a.ownedQuantity("MSFT"))));
        // 1000 - 350.00 + 137.50
        assertEquals(0, new BigDecimal("787.50").compareTo(users.findById(u.id()).orElseThrow().balance()));
    }

    @Test
    void failedWorkRollsBackBalance() {
        User u = users.insert("ali", "Ali", "h", "s");
        new FundsService(accounts, history).deposit(u.id(), new BigDecimal("100.00"));
        assertThrows(IllegalStateException.class, () -> accounts.withLockedAccount(u.id(), a -> {
            a.setBalance(new BigDecimal("5.00"));
            a.insertTransfer(new FundTransfer(0, u.id(), TransferType.DEPOSIT, new BigDecimal("1.00"),
                    new BigDecimal("5.00"), null));
            throw new IllegalStateException("boom");
        }));
        assertEquals(0, new BigDecimal("100.00").compareTo(users.findById(u.id()).orElseThrow().balance()));
        assertEquals(1, history.transfersFor(u.id()).size());
    }

    @Test
    void unknownUserIsValidationException() {
        ValidationException e = assertThrows(ValidationException.class,
                () -> accounts.withLockedAccount(4242, a -> a.balance()));
        assertEquals("User not found", e.getMessage());
    }

    @Test
    void tradesAreOldestFirst() {
        User u = users.insert("ali", "Ali", "h", "s");
        new FundsService(accounts, history).deposit(u.id(), new BigDecimal("1000.00"));
        TradingService trading = new TradingService(accounts);
        Trade first = trading.buy(u.id(), ASSET, new BigDecimal("1"), quote("100.00"));
        Trade second = trading.sell(u.id(), ASSET, new BigDecimal("1"), quote("105.00"));
        List<Trade> list = history.tradesFor(u.id());
        assertEquals(2, list.size());
        assertEquals(first.id(), list.get(0).id());
        assertEquals(second.id(), list.get(1).id());
        assertEquals(TradeSide.BUY, list.get(0).side());
        assertEquals(TradeSide.SELL, list.get(1).side());
        assertEquals("Apple", list.get(0).assetName());
        assertEquals(AssetCategory.STOCK, list.get(0).category());
        assertNotNull(list.get(0).createdAt());
    }
}
