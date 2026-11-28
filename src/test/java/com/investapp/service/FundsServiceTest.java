package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.fakes.InMemoryStore;
import com.investapp.model.FundTransfer;
import com.investapp.model.TransferType;
import java.math.BigDecimal;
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
}
