package com.investapp.dao;

import com.investapp.model.FundTransfer;
import com.investapp.model.Trade;
import java.util.List;

public interface HistoryDao {
    /** Oldest first. */
    List<Trade> tradesFor(long userId);

    /** Newest first. */
    List<FundTransfer> transfersFor(long userId);
}
