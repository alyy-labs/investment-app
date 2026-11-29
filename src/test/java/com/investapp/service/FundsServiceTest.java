package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.fakes.InMemoryStore;
import com.investapp.dao.HistoryDao;
import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.BalanceChange;
import com.investapp.model.FundTransfer;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.model.TransferType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FundsServiceTest {
    private InMemoryStore store;
    private FundsService funds;
    private long uid;

    @BeforeEach
    void setUp() {
        store = new InMemoryStore();
        funds = new FundsService(store, store);
        uid = store.insert("ali", "Ali Khan", "h", "s").id();
    }

    private BigDecimal balance() {
        return store.findById(uid).orElseThrow().balance();
    }

    private String msg(Runnable r) {
        return assertThrows(ValidationException.class, r::run).getMessage();
    }

    @Test
    void depositUpdatesBalanceAndRecordsTransfer() {
        FundTransfer t = funds.deposit(uid, new BigDecimal("500.00"));
        assertEquals(new BigDecimal("500.00"), t.balanceAfter());
        assertEquals(TransferType.DEPOSIT, t.type());
        assertEquals(new BigDecimal("500.00"), balance());
    }

    @Test
    void withdrawAfterDeposit() {
        funds.deposit(uid, new BigDecimal("500.00"));
        FundTransfer t = funds.withdraw(uid, new BigDecimal("200.00"));
        assertEquals(new BigDecimal("300.00"), t.balanceAfter());
        assertEquals(TransferType.WITHDRAWAL, t.type());
        assertEquals(new BigDecimal("300.00"), balance());
    }

    @Test
    void withdrawMoreThanBalanceFailsAndChangesNothing() {
        funds.deposit(uid, new BigDecimal("100.00"));
        assertEquals("Insufficient balance", msg(() -> funds.withdraw(uid, new BigDecimal("100.01"))));
        assertEquals(new BigDecimal("100.00"), balance());
        assertEquals(1, funds.history(uid).size());
    }

    @Test
    void depositCap() {
        assertEquals("Maximum deposit is $1,000,000.00",
                msg(() -> funds.deposit(uid, new BigDecimal("1000000.01"))));
        assertEquals(0, funds.history(uid).size());
        funds.deposit(uid, new BigDecimal("1000000.00"));
        assertEquals(new BigDecimal("1000000.00"), balance());
    }

    @Test
    void nonPositiveAmountRejected() {
        assertEquals("Amount must be greater than zero", msg(() -> funds.deposit(uid, BigDecimal.ZERO)));
        assertEquals("Amount must be greater than zero", msg(() -> funds.deposit(uid, new BigDecimal("-5"))));
        assertEquals("Amount must be greater than zero", msg(() -> funds.withdraw(uid, BigDecimal.ZERO)));
        assertEquals("Amount must be greater than zero", msg(() -> funds.withdraw(uid, null)));
        assertEquals("Amount must be greater than zero", msg(() -> funds.deposit(uid, new BigDecimal("0.004"))));
    }

    @Test
    void historyNewestFirst() {
        funds.deposit(uid, new BigDecimal("100.00"));
        funds.withdraw(uid, new BigDecimal("30.00"));
        List<FundTransfer> h = funds.history(uid);
        assertEquals(2, h.size());
        assertEquals(TransferType.WITHDRAWAL, h.get(0).type());
        assertEquals(TransferType.DEPOSIT, h.get(1).type());
    }

    private static Quote aapl(String price) {
        Asset a = Assets.bySymbol("AAPL").orElseThrow();
        return new Quote(a, new BigDecimal(price), BigDecimal.ZERO, BigDecimal.ZERO, Instant.now(), PriceSource.LIVE);
    }

    @Test
    void balanceHistoryMergesTransfersAndTradesNewestFirst() {
        TradingService trading = new TradingService(store);
        Asset aapl = Assets.bySymbol("AAPL").orElseThrow();
        funds.deposit(uid, new BigDecimal("1000"));
        trading.buy(uid, aapl, new BigDecimal("2"), aapl("358.54"));
        trading.sell(uid, aapl, new BigDecimal("1.00000000"), aapl("360"));
        funds.withdraw(uid, new BigDecimal("100"));

        List<BalanceChange> h = funds.balanceHistory(uid);
        assertEquals(4, h.size());
        assertEquals("Withdrawal", h.get(0).description());
        assertEquals(new BigDecimal("-100.00"), h.get(0).amount());
        assertEquals(new BigDecimal("542.92"), h.get(0).balanceAfter());
        assertEquals("Sell 1 AAPL", h.get(1).description());
        assertEquals(new BigDecimal("360.00"), h.get(1).amount());
        assertEquals(new BigDecimal("642.92"), h.get(1).balanceAfter());
        assertEquals("Buy 2 AAPL", h.get(2).description());
        assertEquals(new BigDecimal("-717.08"), h.get(2).amount());
        assertEquals(new BigDecimal("282.92"), h.get(2).balanceAfter());
        assertEquals("Deposit", h.get(3).description());
        assertEquals(new BigDecimal("1000.00"), h.get(3).amount());
        assertEquals(new BigDecimal("1000.00"), h.get(3).balanceAfter());
        assertEquals(balance(), h.get(0).balanceAfter());
    }

    @Test
    void balanceHistoryOrdersSameSecondRowsByTheBalanceChain() {
        // All four rows share one timestamp, and ids across the two tables say nothing about the real order:
        // deposit 1000 -> buy 717.08 -> withdraw 100 -> sell 360.
        LocalDateTime t = LocalDateTime.of(2026, 11, 29, 13, 41, 31);
        HistoryDao same = new HistoryDao() {
            @Override
            public List<Trade> tradesFor(long userId) {
                return List.of(
                        new Trade(1, userId, "AAPL", "Apple Inc.", AssetCategory.STOCK, TradeSide.BUY,
                                new BigDecimal("2"), new BigDecimal("358.54"), new BigDecimal("717.08"),
                                new BigDecimal("282.92"), t),
                        new Trade(2, userId, "AAPL", "Apple Inc.", AssetCategory.STOCK, TradeSide.SELL,
                                new BigDecimal("1"), new BigDecimal("360"), new BigDecimal("360.00"),
                                new BigDecimal("542.92"), t));
            }

            @Override
            public List<FundTransfer> transfersFor(long userId) {
                return List.of(
                        new FundTransfer(9, userId, TransferType.WITHDRAWAL, new BigDecimal("100.00"),
                                new BigDecimal("182.92"), t),
                        new FundTransfer(8, userId, TransferType.DEPOSIT, new BigDecimal("1000.00"),
                                new BigDecimal("1000.00"), t));
            }
        };
        List<BalanceChange> h = new FundsService(store, same).balanceHistory(uid);
        assertEquals(List.of("Sell 1 AAPL", "Withdrawal", "Buy 2 AAPL", "Deposit"),
                h.stream().map(BalanceChange::description).toList());
    }
}
