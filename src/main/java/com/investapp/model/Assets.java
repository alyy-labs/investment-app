package com.investapp.model;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Fixed catalog of the 40 tradable assets (10 per category). */
public final class Assets {

    private static final Map<AssetCategory, List<Asset>> BY_CATEGORY = new EnumMap<>(AssetCategory.class);
    private static final Map<String, Asset> BY_SYMBOL = new LinkedHashMap<>();

    static {
        register(AssetCategory.STOCK,
                ticker(AssetCategory.STOCK, "AAPL", "Apple Inc."),
                ticker(AssetCategory.STOCK, "MSFT", "Microsoft Corp."),
                ticker(AssetCategory.STOCK, "GOOGL", "Alphabet Inc."),
                ticker(AssetCategory.STOCK, "AMZN", "Amazon.com Inc."),
                ticker(AssetCategory.STOCK, "NVDA", "NVIDIA Corp."),
                ticker(AssetCategory.STOCK, "META", "Meta Platforms Inc."),
                ticker(AssetCategory.STOCK, "TSLA", "Tesla Inc."),
                ticker(AssetCategory.STOCK, "JPM", "JPMorgan Chase & Co."),
                ticker(AssetCategory.STOCK, "V", "Visa Inc."),
                ticker(AssetCategory.STOCK, "KO", "Coca-Cola Co."));
        register(AssetCategory.COMMODITY,
                ticker(AssetCategory.COMMODITY, "GLD", "Gold (GLD)"),
                ticker(AssetCategory.COMMODITY, "SLV", "Silver (SLV)"),
                ticker(AssetCategory.COMMODITY, "PPLT", "Platinum (PPLT)"),
                ticker(AssetCategory.COMMODITY, "PALL", "Palladium (PALL)"),
                ticker(AssetCategory.COMMODITY, "CPER", "Copper (CPER)"),
                ticker(AssetCategory.COMMODITY, "USO", "Crude Oil (USO)"),
                ticker(AssetCategory.COMMODITY, "UNG", "Natural Gas (UNG)"),
                ticker(AssetCategory.COMMODITY, "CORN", "Corn (CORN)"),
                ticker(AssetCategory.COMMODITY, "WEAT", "Wheat (WEAT)"),
                ticker(AssetCategory.COMMODITY, "DBA", "Agriculture (DBA)"));
        register(AssetCategory.ETF,
                ticker(AssetCategory.ETF, "SPY", "SPDR S&P 500 ETF"),
                ticker(AssetCategory.ETF, "QQQ", "Invesco QQQ Trust"),
                ticker(AssetCategory.ETF, "VOO", "Vanguard S&P 500 ETF"),
                ticker(AssetCategory.ETF, "VTI", "Vanguard Total Stock Market ETF"),
                ticker(AssetCategory.ETF, "IWM", "iShares Russell 2000 ETF"),
                ticker(AssetCategory.ETF, "DIA", "SPDR Dow Jones Industrial Average ETF"),
                ticker(AssetCategory.ETF, "VEA", "Vanguard FTSE Developed Markets ETF"),
                ticker(AssetCategory.ETF, "VWO", "Vanguard FTSE Emerging Markets ETF"),
                ticker(AssetCategory.ETF, "AGG", "iShares Core U.S. Aggregate Bond ETF"),
                ticker(AssetCategory.ETF, "XLK", "Technology Select Sector SPDR Fund"));
        register(AssetCategory.CRYPTO,
                crypto("BTC", "Bitcoin", "bitcoin"),
                crypto("ETH", "Ethereum", "ethereum"),
                crypto("BNB", "BNB", "binancecoin"),
                crypto("SOL", "Solana", "solana"),
                crypto("XRP", "XRP", "ripple"),
                crypto("ADA", "Cardano", "cardano"),
                crypto("DOGE", "Dogecoin", "dogecoin"),
                crypto("TRX", "TRON", "tron"),
                crypto("AVAX", "Avalanche", "avalanche-2"),
                crypto("LINK", "Chainlink", "chainlink"));
    }

    private Assets() {}

    private static Asset ticker(AssetCategory category, String symbol, String name) {
        return new Asset(symbol, name, category, symbol);
    }

    private static Asset crypto(String symbol, String name, String coinGeckoId) {
        return new Asset(symbol, name, AssetCategory.CRYPTO, coinGeckoId);
    }

    private static void register(AssetCategory category, Asset... assets) {
        BY_CATEGORY.put(category, List.copyOf(Arrays.asList(assets)));
        for (Asset a : assets) {
            BY_SYMBOL.put(a.symbol(), a);
        }
    }

    public static List<Asset> of(AssetCategory category) {
        return BY_CATEGORY.get(category);
    }

    public static Optional<Asset> bySymbol(String symbol) {
        return Optional.ofNullable(BY_SYMBOL.get(symbol));
    }
}
