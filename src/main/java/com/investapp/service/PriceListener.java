package com.investapp.service;

import com.investapp.model.AssetCategory;
import com.investapp.model.Quote;
import java.util.List;

/** Observer notified (on the calling thread) whenever quotes for a category are served. */
public interface PriceListener {
    void pricesUpdated(AssetCategory category, List<Quote> quotes);
}
