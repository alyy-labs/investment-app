package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.fakes.InMemoryStore;
import com.investapp.model.Asset;
import com.investapp.model.Assets;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TradingServiceTest {
    private InMemoryStore store;
    private TradingService trading;
    private long uid;
    private Asset aapl;

    @BeforeEach
    void setUp() {
        store = new InMemoryStore();
        trading = new TradingService(store);
        uid = store.insert("ali", "Ali Khan", "h", "s").id();
        new FundsService(store, store).deposit(uid, new BigDecimal("1000.00"));
        aapl = Assets.bySymbol("AAPL").orElseThrow();
    }

    private Quote quote(Asset a, String price) {
        return new Quote(a, new BigDecimal(price), BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), PriceSource.LIVE);
    }

    private BigDecimal balance() {
        return store.findById(uid).orElseThrow().balance();
    }

    private String msg(Runnable r) {
        return assertThrows(ValidationException.class, r::run).getMessage();
    }

    @Test
    void buyRecordsTradeAndUpdatesBalance() {
        Trade t = trading.buy(uid, aapl, new BigDecimal("2"), quote(aapl, "231.40"));
        assertEquals(new BigDecimal("462.80"), t.total());
        assertEquals(new BigDecimal("537.20"), t.balanceAfter());
        assertEquals(TradeSide.BUY, t.side());
        assertEquals(new BigDecimal("231.40"), t.unitPrice());
        assertEquals(new BigDecimal("537.20"), balance());
    }

    @Test
    void buyExceedingBalanceFailsAndWritesNothing() {
        assertEquals("Insufficient balance", msg(() -> trading.buy(uid, aapl, new BigDecimal("5"), quote(aapl, "231.40"))));
        assertEquals(new BigDecimal("1000.00"), balance());
        assertTrue(store.tradesFor(uid).isEmpty());
    }

    @Test
    void buyRejectsTotalBelowOneCent() {
        assertEquals("Order total must be at least $0.01",
                msg(() -> trading.buy(uid, aapl, new BigDecimal("0.0001"), quote(aapl, "1.20"))));
        assertTrue(store.tradesFor(uid).isEmpty());
    }

    @Test
    void sellRejectsTotalBelowOneCent() {
        trading.buy(uid, aapl, new BigDecimal("2"), quote(aapl, "231.40"));
        assertEquals("Order total must be at least $0.01",
                msg(() -> trading.sell(uid, aapl, new BigDecimal("0.0001"), quote(aapl, "1.20"))));
        assertEquals(1, store.tradesFor(uid).size());
    }

    @Test
    void nonPositiveQuantityRejected() {
        assertEquals("Quantity must be greater than zero",
                msg(() -> trading.buy(uid, aapl, BigDecimal.ZERO, quote(aapl, "10.00"))));
        assertEquals("Quantity must be greater than zero",
                msg(() -> trading.buy(uid, aapl, new BigDecimal("-1"), quote(aapl, "10.00"))));
        assertEquals("Quantity must be greater than zero",
                msg(() -> trading.sell(uid, aapl, null, quote(aapl, "10.00"))));
    }

    @Test
    void mismatchedQuoteRejected() {
        Asset msft = Assets.bySymbol("MSFT").orElseThrow();
        assertThrows(IllegalArgumentException.class,
                () -> trading.buy(uid, aapl, BigDecimal.ONE, quote(msft, "10.00")));
        assertThrows(IllegalArgumentException.class,
                () -> trading.sell(uid, aapl, BigDecimal.ONE, quote(msft, "10.00")));
    }

    @Test
    void sellReducesHoldingAndCreditsBalance() {
        trading.buy(uid, aapl, new BigDecimal("2"), quote(aapl, "231.40"));
        BigDecimal before = balance();
        Trade t = trading.sell(uid, aapl, BigDecimal.ONE, quote(aapl, "240.00"));
        assertEquals(TradeSide.SELL, t.side());
        assertEquals(new BigDecimal("240.00"), t.total());
        assertEquals(before.add(new BigDecimal("240.00")), t.balanceAfter());
        assertEquals(t.balanceAfter(), balance());
        BigDecimal owned = store.withLockedAccount(uid, a -> a.ownedQuantity("AAPL"));
        assertEquals(0, BigDecimal.ONE.compareTo(owned));
    }

    @Test
    void sellMoreThanOwnedRejected() {
        trading.buy(uid, aapl, BigDecimal.ONE, quote(aapl, "100.00"));
        assertEquals("You only own 1 AAPL",
                msg(() -> trading.sell(uid, aapl, new BigDecimal("1.5"), quote(aapl, "100.00"))));
    }

    @Test
    void sellWithNothingOwnedRejected() {
        assertEquals("You don't own any AAPL",
                msg(() -> trading.sell(uid, aapl, BigDecimal.ONE, quote(aapl, "100.00"))));
    }

    @Test
    void totalForRoundsHalfUp() {
        assertEquals(new BigDecimal("0.01"), TradingService.totalFor(new BigDecimal("0.0005"), new BigDecimal("10")));
        assertEquals(new BigDecimal("462.80"), TradingService.totalFor(new BigDecimal("2"), new BigDecimal("231.40")));
    }
}
