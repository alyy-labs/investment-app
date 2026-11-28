package com.investapp.model;

public enum AssetCategory {
    STOCK("Stocks"),
    ETF("ETFs"),
    COMMODITY("Commodities"),
    CRYPTO("Cryptocurrency");

    private final String displayName;

    AssetCategory(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
