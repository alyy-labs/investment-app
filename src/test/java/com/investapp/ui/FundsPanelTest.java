package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.investapp.model.TransferType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class FundsPanelTest {
    @Test
    void successTexts() {
        assertEquals("Deposited $500.00", FundsPanel.successText(TransferType.DEPOSIT, new BigDecimal("500")));
        assertEquals("Withdrew $1,234.50", FundsPanel.successText(TransferType.WITHDRAWAL, new BigDecimal("1234.5")));
    }

    @Test
    void typeAndDateTexts() {
        assertEquals("Deposit", FundsPanel.typeText(TransferType.DEPOSIT));
        assertEquals("Withdrawal", FundsPanel.typeText(TransferType.WITHDRAWAL));
        assertEquals("2026-11-29 09:05", FundsPanel.dateText(LocalDateTime.of(2026, 11, 29, 9, 5, 42)));
        assertEquals("", FundsPanel.dateText(null));
    }
}
