package com.investapp.service;

import com.investapp.model.AssetCategory;
import com.investapp.model.Quote;
import java.util.List;

/**
 * Observer notified whenever quotes for a category are fetched. It runs on the thread that asked for the quotes,
 * which is usually a background worker: Swing listeners must hop to the EDT themselves.
 */
public interface PriceListener {
    void pricesUpdated(AssetCategory category, List<Quote> quotes);
}
