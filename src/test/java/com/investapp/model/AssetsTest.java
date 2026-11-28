package com.investapp.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AssetsTest {

    @Test
    void eachCategoryHasTenAssets() {
        for (AssetCategory c : AssetCategory.values()) {
            assertEquals(10, Assets.of(c).size(), c.name());
        }
    }

    @Test
    void allSymbolsAreUnique() {
        Set<String> symbols = new HashSet<>();
        for (AssetCategory c : AssetCategory.values()) {
            Assets.of(c).forEach(a -> symbols.add(a.symbol()));
        }
        assertEquals(40, symbols.size());
    }

    @Test
    void lookupBySymbol() {
        assertEquals("Gold (GLD)", Assets.bySymbol("GLD").get().name());
        assertEquals("bitcoin", Assets.bySymbol("BTC").get().apiId());
        assertTrue(Assets.bySymbol("NOPE").isEmpty());
    }

    @Test
    void orderAndDisplayNames() {
        assertEquals("AAPL", Assets.of(AssetCategory.STOCK).get(0).symbol());
        assertEquals("LINK", Assets.of(AssetCategory.CRYPTO).get(9).symbol());
        assertEquals("Stocks", AssetCategory.STOCK.displayName());
        assertEquals("ETFs", AssetCategory.ETF.displayName());
        assertEquals("Commodities", AssetCategory.COMMODITY.displayName());
        assertEquals("Cryptocurrency", AssetCategory.CRYPTO.displayName());
    }
}
