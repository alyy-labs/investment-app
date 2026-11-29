package com.investapp;

import com.investapp.api.CoinGeckoProvider;
import com.investapp.api.FinnhubNewsProvider;
import com.investapp.api.FinnhubProvider;
import com.investapp.api.HttpFetcher;
import com.investapp.api.JdkHttpFetcher;
import com.investapp.api.MarketDataProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.dao.Database;
import com.investapp.dao.DatabaseUnavailableException;
import com.investapp.dao.JdbcAccountStore;
import com.investapp.dao.JdbcHistoryDao;
import com.investapp.dao.JdbcUserDao;
import com.investapp.model.AssetCategory;
import com.investapp.service.AuthService;
import com.investapp.service.FundsService;
import com.investapp.service.MarketService;
import com.investapp.service.NewsService;
import com.investapp.service.PortfolioService;
import com.investapp.service.TradingService;
import com.investapp.ui.AppContext;
import com.investapp.ui.LoginFrame;
import com.investapp.ui.Theme;
import com.investapp.util.AppConfig;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) {
        AppContext ctx;
        try {
            onEdt(Theme::install);
            AppConfig config = AppConfig.load(Path.of("config.properties"));
            Database db = new Database(config.dbUrl(), config.dbUser(), config.dbPassword());
            checkConnection(db);
            ctx = buildContext(config, db);
        } catch (IllegalStateException | DatabaseUnavailableException e) {
            onEdt(() -> JOptionPane.showMessageDialog(null, e.getMessage(), "Investment Tracker",
                    JOptionPane.ERROR_MESSAGE));
            System.exit(1);
            return;
        } catch (RuntimeException e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            onEdt(() -> JOptionPane.showMessageDialog(null, "Something went wrong: " + msg, "Investment Tracker",
                    JOptionPane.ERROR_MESSAGE));
            System.exit(1);
            return;
        }

        AppContext started = ctx;
        SwingUtilities.invokeLater(() -> new LoginFrame(started).setVisible(true));
    }

    /** Opens and closes one connection so a stopped MySQL is reported before any window appears. */
    private static void checkConnection(Database db) {
        try (Connection c = db.connect()) {
            // reachable
        } catch (SQLException ignored) {
            // failure while closing a connection that did open: the database is reachable
        }
    }

    /** Wires the real providers, DAOs and services. */
    public static AppContext buildContext(AppConfig config, Database db) {
        HttpFetcher http = new JdkHttpFetcher();
        Clock clock = Clock.systemDefaultZone();
        String key = config.finnhubKey();
        SnapshotStore snapshot = SnapshotStore.loadDefault();

        MarketDataProvider finnhub = new FinnhubProvider(http, key, clock);
        Map<AssetCategory, MarketDataProvider> providers = new EnumMap<>(AssetCategory.class);
        providers.put(AssetCategory.STOCK, finnhub);
        providers.put(AssetCategory.ETF, finnhub);
        providers.put(AssetCategory.COMMODITY, finnhub);
        providers.put(AssetCategory.CRYPTO, new CoinGeckoProvider(http, clock));

        JdbcUserDao userDao = new JdbcUserDao(db);
        JdbcAccountStore accounts = new JdbcAccountStore(db);
        JdbcHistoryDao history = new JdbcHistoryDao(db);
        return new AppContext(
                new AuthService(userDao),
                new FundsService(accounts, history),
                new TradingService(accounts),
                new PortfolioService(history),
                new MarketService(providers, snapshot, clock),
                new NewsService(new FinnhubNewsProvider(http, key), snapshot),
                userDao);
    }

    private static void onEdt(Runnable r) {
        try {
            SwingUtilities.invokeAndWait(r);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            if (e.getCause() instanceof Error err) {
                throw err;
            }
            throw new RuntimeException(e.getCause().getMessage(), e.getCause());
        }
    }
}
