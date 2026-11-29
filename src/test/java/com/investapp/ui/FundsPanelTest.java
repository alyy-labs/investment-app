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
    void dateTexts() {
        assertEquals("2026-11-29 09:05", FundsPanel.dateText(LocalDateTime.of(2026, 11, 29, 9, 5, 42)));
        assertEquals("", FundsPanel.dateText(null));
    }

    @Test
    void historyModelShowsSignedAmountsAndDescriptions() {
        FundsPanel.HistoryTableModel m = new FundsPanel.HistoryTableModel();
        m.setRows(java.util.List.of(new com.investapp.model.BalanceChange(LocalDateTime.of(2026, 11, 29, 13, 41),
                "Buy 2 AAPL", new BigDecimal("-717.08"), new BigDecimal("282.92"))));
        assertEquals("2026-11-29 13:41", m.getValueAt(0, 0));
        assertEquals("Buy 2 AAPL", m.getValueAt(0, 1));
        assertEquals(new BigDecimal("-717.08"), m.getValueAt(0, 2));
        assertEquals("-$717.08", Renderers.signedMoney((BigDecimal) m.getValueAt(0, 2)));
        assertEquals("+$360.00", Renderers.signedMoney(new BigDecimal("360")));
    }
}
