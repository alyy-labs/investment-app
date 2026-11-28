package com.investapp.dao;

import com.investapp.model.FundTransfer;
import com.investapp.model.Trade;
import java.math.BigDecimal;

public interface LockedAccount {
    BigDecimal balance();

    /** Sum of BUY quantities minus SELL quantities for the symbol. */
    BigDecimal ownedQuantity(String symbol);

    void setBalance(BigDecimal balance);

    /** Persists the draft; returns the row with id and createdAt set. */
    Trade insertTrade(Trade draft);

    FundTransfer insertTransfer(FundTransfer draft);
}
