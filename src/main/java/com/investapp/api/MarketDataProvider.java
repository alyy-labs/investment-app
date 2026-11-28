package com.investapp.api;

import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Quote;
import java.io.IOException;
import java.util.List;

public interface MarketDataProvider {
    /** Returns quotes only for the assets priced successfully. */
    List<Quote> getQuotes(AssetCategory category, List<Asset> assets) throws IOException;
}
