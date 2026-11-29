package com.investapp.ui;

import com.investapp.Main;
import com.investapp.api.CoinGeckoProvider;
import com.investapp.api.FinnhubNewsProvider;
import com.investapp.api.FinnhubProvider;
import com.investapp.api.HttpFetcher;
import com.investapp.api.JdkHttpFetcher;
import com.investapp.api.MarketDataProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.dao.Database;
import com.investapp.model.AssetCategory;
import com.investapp.model.Quote;
import com.investapp.service.MarketService;
import com.investapp.service.NewsService;
import com.investapp.util.AppConfig;
import com.investapp.util.Money;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Dev-only launcher for screenshot checks (test scope, never shipped). It drives the real windows by component
 * name, the way a user would type and click. Usage (exec:java, classpathScope=test): mode = login-error |
 * register-mismatch | register-and-login | main | logout | market | snapshot | crypto | task12 | news | news-snapshot | task17 | task17-offline | task17-timing. For
 * market/snapshot/task12/news the second argument is the screenshot directory; snapshot runs with every price provider
 * failing, as if offline. task12 registers a fresh user (third argument, default preview12) and runs the Holdings/Funds
 * checks. news opens the News tab; news-snapshot does the same with only the news provider failing.
 */
public final class UiPreview {
    private static File shots;

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "main";
        AppConfig config = AppConfig.load(Path.of("config.properties"));
        if (mode.equals("task17-timing")) {
            task17Timing(config.finnhubKey());
            System.exit(0);
        }
        SwingUtilities.invokeAndWait(Theme::install);
        Database db = new Database(config.dbUrl(), config.dbUser(), config.dbPassword());
        AppContext real = Main.buildContext(config, db);
        AppContext ctx = switch (mode) {
            case "snapshot" -> offline(real);
            case "news-snapshot" -> newsOffline(real);
            case "task17-offline" -> withFetcher(real, config.finnhubKey(), THROWING);
            default -> real;
        };

        SwingUtilities.invokeAndWait(() -> new LoginFrame(ctx).setVisible(true));
        Thread.sleep(800);
        switch (mode) {
            case "market", "snapshot" -> {
                shots = new File(args.length > 1 ? args[1] : ".");
                try {
                    market(ctx, db, mode, args.length > 3 ? args[2] : "demo", args.length > 3 ? args[3] : "demo123");
                } finally {
                    System.exit(0);
                }
            }
            case "task12" -> {
                shots = new File(args.length > 1 ? args[1] : ".");
                try {
                    task12(ctx, db, args.length > 2 ? args[2] : "preview12");
                } finally {
                    System.exit(0);
                }
            }
            case "task17", "task17-offline", "task17-zero" -> {
                shots = new File(args.length > 1 ? args[1] : ".");
                String user = args.length > 2 ? args[2] : "demo17";
                try {
                    if (mode.equals("task17")) {
                        task17(ctx, db, user);
                    } else if (mode.equals("task17-zero")) {
                        task17Zero(user);
                    } else {
                        task17Offline(ctx, db, user);
                    }
                } catch (Throwable t) {
                    t.printStackTrace(System.out);
                } finally {
                    System.exit(0);
                }
            }
            case "news", "news-snapshot" -> {
                shots = new File(args.length > 1 ? args[1] : ".");
                try {
                    news(mode);
                } finally {
                    System.exit(0);
                }
            }
            case "crypto" -> {
                shots = new File(args.length > 1 ? args[1] : ".");
                try {
                    login("demo", "demo123");
                    MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
                    onEdt(() -> ((JTabbedPane) find(mf, "categories")).setSelectedIndex(3));
                    waitLoaded(mf);
                    onEdt(() -> {
                        JTable t = (JTable) find(mf, "table-CRYPTO");
                        int row = rowOf(t, "DOGE");
                        System.out.println("DOGE price=" + t.getValueAt(row, 2) + " change=" + t.getValueAt(row, 3)
                                + " | status: " + mf.statusBar().text());
                    });
                    shoot(mf, "task11-fix-crypto");
                } finally {
                    System.exit(0);
                }
            }
            case "login-error" -> onEdt(() -> {
                Window w = top();
                text(w, "username").setText("demo");
                text(w, "password").setText("wrong-password");
                button(w, "login").doClick();
            });
            case "register-mismatch" -> {
                SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
                Thread.sleep(800);
                onEdt(() -> {
                    Window d = top();
                    text(d, "fullName").setText("Ali Raza");
                    text(d, "username").setText("ali");
                    text(d, "password").setText("secret1");
                    text(d, "confirm").setText("secret2");
                    button(d, "create").doClick();
                });
            }
            case "register-and-login" -> {
                SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
                Thread.sleep(800);
                onEdt(() -> {
                    Window d = top();
                    text(d, "fullName").setText("Ali Raza");
                    text(d, "username").setText("ali");
                    text(d, "password").setText("ali12345");
                    text(d, "confirm").setText("ali12345");
                    button(d, "create").doClick();
                });
                Thread.sleep(2500);
                onEdt(() -> {
                    Window w = top();
                    JLabel msg = (JLabel) find(w, "message");
                    System.out.println("after register: " + msg.getText());
                    text(w, "username").setText("ali");
                    text(w, "password").setText("ali12345");
                    button(w, "login").doClick();
                });
                Thread.sleep(2500);
                onEdt(() -> {
                    Window w = top();
                    if (w instanceof MainFrame mf) {
                        mf.showSnapshot(SnapshotStore.loadDefault().takenOn());
                        System.out.println("header: " + ((JLabel) find(w, "balance")).getText());
                    } else {
                        System.out.println("still on " + w.getClass().getSimpleName() + ": "
                                + ((JLabel) find(w, "message")).getText());
                    }
                });
            }
            default -> {
                login("demo", "demo123");
                Thread.sleep(2500);
                onEdt(() -> {
                    if (top() instanceof MainFrame mf) {
                        mf.showLive(Instant.now());
                        if (mode.equals("logout")) {
                            button(mf, "logout").doClick();
                            System.out.println("after logout: " + top().getClass().getSimpleName()
                                    + ", main showing=" + mf.isShowing());
                        }
                    }
                });
            }
        }
    }

    /** Same services, but every market provider fails, so all prices come from the snapshot. */
    private static AppContext offline(AppContext c) {
        MarketDataProvider down = (category, assets) -> {
            throw new IOException("network down (preview)");
        };
        Map<AssetCategory, MarketDataProvider> providers = new EnumMap<>(AssetCategory.class);
        for (AssetCategory cat : AssetCategory.values()) {
            providers.put(cat, down);
        }
        MarketService offline = new MarketService(providers, SnapshotStore.loadDefault(), Clock.systemDefaultZone());
        return new AppContext(c.authService, c.fundsService, c.tradingService, c.portfolioService, offline,
                c.newsService, c.userDao);
    }

    /** Same services, but the news provider fails, so headlines come from the snapshot (prices stay live). */
    private static AppContext newsOffline(AppContext c) {
        NewsService offline = new NewsService(() -> {
            throw new IOException("network down (preview)");
        }, SnapshotStore.loadDefault());
        return new AppContext(c.authService, c.fundsService, c.tradingService, c.portfolioService, c.marketService,
                offline, c.userDao);
    }

    /** Logs in as demo, lets the Market load finish, opens News, and checks what loaded. */
    private static void news(String mode) throws Exception {
        login("demo", "demo123");
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        waitLoaded(mf); // Market's own status update must land before News can change it
        onEdt(() -> System.out.println("before News: list rows=" + ((JList<?>) find(mf, "newsList")).getModel()
                .getSize() + " | status: " + mf.statusBar().text()));
        JTabbedPane tabs = (JTabbedPane) find(mf, "tabs");
        onEdt(() -> tabs.setSelectedIndex(3));
        Thread.sleep(200);
        onEdt(() -> System.out.println("loading visible=" + find(mf, "newsLoading").isVisible()
                + " refresh enabled=" + find(mf, "newsRefresh").isEnabled()));
        waitFor(() -> find(mf, "newsLoading").isVisible() ? null : Boolean.TRUE, 30000);
        Thread.sleep(500);
        onEdt(() -> {
            JList<?> list = (JList<?>) find(mf, "newsList");
            System.out.println("news rows=" + list.getModel().getSize() + " | note: " + label(mf, "newsNote")
                    + " | status: " + mf.statusBar().text() + " | refresh enabled=" + find(mf, "newsRefresh")
                    .isEnabled());
            for (int i = 0; i < Math.min(3, list.getModel().getSize()); i++) {
                com.investapp.model.NewsItem n = (com.investapp.model.NewsItem) list.getModel().getElementAt(i);
                System.out.println("  " + n.headline() + " | " + n.source() + " | link ok="
                        + NewsPanel.uriOf(n.url()).isPresent());
            }
        });
        shoot(mf, mode.equals("news") ? "task13-news" : "task13-news-snapshot");
        // Scroll to the first story with its own summary (many feed items only repeat the headline).
        AtomicReference<Integer> withSummary = new AtomicReference<>(-1);
        onEdt(() -> {
            JList<?> list = (JList<?>) find(mf, "newsList");
            for (int i = 0; i < list.getModel().getSize(); i++) {
                com.investapp.model.NewsItem n = (com.investapp.model.NewsItem) list.getModel().getElementAt(i);
                if (!NewsPanel.summaryText(n.headline(), n.summary()).isEmpty()) {
                    withSummary.set(i);
                    list.setSelectedIndex(i);
                    list.ensureIndexIsVisible(Math.min(i + 3, list.getModel().getSize() - 1));
                    System.out.println("first summary row " + i + ": " + NewsPanel.summaryText(n.headline(),
                            n.summary()));
                    break;
                }
            }
        });
        if (withSummary.get() >= 0) {
            shoot(mf, mode.equals("news") ? "task13-news-summary" : "task13-news-snapshot-summary");
        }
        // Refresh again: the tab must reload without errors and not double up the rows.
        onEdt(() -> ((AbstractButton) find(mf, "newsRefresh")).doClick());
        Thread.sleep(200);
        waitFor(() -> find(mf, "newsLoading").isVisible() ? null : Boolean.TRUE, 30000);
        Thread.sleep(300);
        onEdt(() -> System.out.println("after refresh rows=" + ((JList<?>) find(mf, "newsList")).getModel().getSize()));
    }

    private static void market(AppContext ctx, Database db, String mode, String user, String pass)
            throws Exception {
        String prefix = "task11-" + mode + "-";
        login(user, pass);
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        long userId = ctx.currentUser().id();
        waitLoaded(mf);
        onEdt(() -> System.out.println("balance " + ctx.currentUser().balance() + ", funds hint visible="
                + find(mf, "fundsHint").isVisible()));
        if (ctx.currentUser().balance().signum() == 0) {
            shoot(mf, prefix + "zero-balance");
        }
        if (ctx.currentUser().balance().compareTo(new BigDecimal("1000")) < 0) {
            ctx.fundsService.deposit(userId, new BigDecimal("1000"));
            System.out.println("deposited 1000 via FundsService");
            onEdt(mf::refreshBalance);
            Thread.sleep(1000);
            onEdt(() -> System.out.println("after deposit, funds hint visible=" + find(mf, "fundsHint").isVisible()));
        }

        JTabbedPane cats = (JTabbedPane) find(mf, "categories");
        MarketPanel panel = (MarketPanel) find(mf, "market");
        String[] names = {"stocks", "commodities", "etfs", "crypto"};
        for (int i = 0; i < 4; i++) {
            int idx = i;
            onEdt(() -> cats.setSelectedIndex(idx));
            waitLoaded(mf);
            onEdt(() -> {
                JTable t = (JTable) find(mf, "table-" + panel.selected().name());
                System.out.println("tab " + cats.getTitleAt(idx) + ": rows=" + t.getRowCount()
                        + " first=" + t.getValueAt(0, 0) + " " + t.getValueAt(0, 2)
                        + " | status: " + mf.statusBar().text());
            });
            shoot(mf, prefix + names[i]);
        }
        onEdt(() -> System.out.println("header: " + ((JLabel) find(mf, "balance")).getText()));

        // Open AAPL from the Stocks tab, as a double-click or Enter would.
        onEdt(() -> cats.setSelectedIndex(0));
        waitLoaded(mf);
        JTable stocks = (JTable) find(mf, "table-STOCK");
        SwingUtilities.invokeLater(() -> {
            int row = rowOf(stocks, "AAPL");
            stocks.setRowSelectionInterval(row, row);
            panel.open(stocks, row);
        });
        AssetDialog dialog = waitFor(() -> top() instanceof AssetDialog d ? d : null, 5000);
        Thread.sleep(1200);
        onEdt(() -> System.out.println("dialog " + label(dialog, "owned") + " price=" + label(dialog, "price")));

        for (String bad : new String[] {"abc", "0"}) {
            onEdt(() -> {
                text(dialog, "quantity").setText(bad);
                button(dialog, "buy").doClick();
                System.out.println("qty '" + bad + "' -> inline: " + label(dialog, "message")
                        + " | estimate: '" + label(dialog, "estimate") + "'");
            });
        }
        shoot(dialog, prefix + "dialog-invalid");
        onEdt(() -> text(dialog, "quantity").setText("100000"));
        SwingUtilities.invokeLater(() -> button(dialog, "buy").doClick());
        answer(waitFor(UiPreview::optionPane, 15000), JOptionPane.YES_OPTION, "confirm");
        Thread.sleep(1500);
        onEdt(() -> System.out.println("qty '100000' -> inline: " + label(dialog, "message")
                + " | buy enabled again: " + button(dialog, "buy").isEnabled()));
        shoot(dialog, prefix + "dialog-insufficient");

        long txBefore = count(db, userId);
        BigDecimal balBefore = balance(db, userId);
        onEdt(() -> text(dialog, "quantity").setText("1"));
        Thread.sleep(300);
        onEdt(() -> System.out.println("qty '1' -> " + label(dialog, "estimate")));
        shoot(dialog, prefix + "dialog-estimate");
        // Double-submit: two clicks in one EDT task. The first disables the button, so the second does nothing.
        SwingUtilities.invokeLater(() -> {
            button(dialog, "buy").doClick();
            button(dialog, "buy").doClick();
            System.out.println("after double click: buy enabled=" + button(dialog, "buy").isEnabled());
        });
        JOptionPane confirm = waitFor(UiPreview::optionPane, 15000);
        Thread.sleep(500);
        System.out.println("confirm dialogs open: " + optionPanes().size());
        shoot(SwingUtilities.getWindowAncestor(confirm), prefix + "confirm");
        answer(confirm, JOptionPane.YES_OPTION, "confirm");
        JOptionPane success = waitFor(() -> {
            JOptionPane p = optionPane();
            return p != null && p != confirm ? p : null;
        }, 15000);
        Thread.sleep(500);
        shoot(SwingUtilities.getWindowAncestor(success), prefix + "success");
        answer(success, JOptionPane.OK_OPTION, "success");
        Thread.sleep(2000);

        long txAfter = count(db, userId);
        BigDecimal balAfter = balance(db, userId);
        BigDecimal lastTotal = decimal(db,
                "SELECT total FROM transactions WHERE user_id = ? ORDER BY id DESC LIMIT 1", userId);
        System.out.println("transactions " + txBefore + " -> " + txAfter + " (new rows: " + (txAfter - txBefore) + ")");
        System.out.println("balance " + balBefore + " -> " + balAfter + " (drop " + balBefore.subtract(balAfter)
                + ", last trade total " + lastTotal + ")");
        onEdt(() -> System.out.println("dialog still open: " + dialog.isDisplayable()
                + " | header: " + label(mf, "balance")));
        shoot(mf, prefix + "after-buy");

        System.out.println("listeners before logout: " + listenerCount(ctx.marketService));
        onEdt(() -> button(mf, "logout").doClick());
        Thread.sleep(800);
        System.out.println("listeners after logout: " + listenerCount(ctx.marketService));
        login(user, pass);
        waitFor(() -> top() instanceof MainFrame m && m != mf ? m : null, 8000);
        Thread.sleep(1500);
        System.out.println("listeners after re-login: " + listenerCount(ctx.marketService));
    }

    /** Fresh user: deposit 1000, buy 2 AAPL (Market), sell 1 (from the Holdings row), withdraw too much, check DB. */
    private static void task12(AppContext ctx, Database db, String user) throws Exception {
        String pass = "preview123";
        SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
        RegisterDialog reg = waitFor(() -> top() instanceof RegisterDialog d ? d : null, 5000);
        onEdt(() -> {
            text(reg, "fullName").setText("Preview Twelve");
            text(reg, "username").setText(user);
            text(reg, "password").setText(pass);
            text(reg, "confirm").setText(pass);
            button(reg, "create").doClick();
        });
        waitFor(() -> top() instanceof LoginFrame ? Boolean.TRUE : null, 8000);
        onEdt(() -> System.out.println("register: " + label(top(), "message")));
        login(user, pass);
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        long userId = ctx.currentUser().id();
        waitLoaded(mf);
        JTabbedPane tabs = (JTabbedPane) find(mf, "tabs");
        HoldingsPanel holdings = (HoldingsPanel) find(mf, "holdings");
        JTable htable = (JTable) find(mf, "holdingsTable");

        onEdt(() -> tabs.setSelectedIndex(1));
        Thread.sleep(1500);
        onEdt(() -> System.out.println("holdings empty-state visible=" + find(mf, "holdingsEmpty").isShowing()
                + " text='" + label(mf, "holdingsEmpty") + "' | " + footer(mf)));
        shoot(mf, "task12-holdings-empty");

        // Deposit 1000; two clicks in one EDT task must create one transfer only.
        onEdt(() -> tabs.setSelectedIndex(2));
        long transfersBefore = decimal(db, "SELECT COUNT(*) FROM fund_transfers WHERE user_id = ?", userId).longValue();
        onEdt(() -> {
            text(mf, "amount").setText("1000");
            button(mf, "deposit").doClick();
            button(mf, "deposit").doClick();
            System.out.println("after double click: deposit enabled=" + button(mf, "deposit").isEnabled());
        });
        waitFor(() -> label(mf, "fundsMessage").isBlank() ? null : Boolean.TRUE, 10000);
        Thread.sleep(1000);
        long transfersAfter = decimal(db, "SELECT COUNT(*) FROM fund_transfers WHERE user_id = ?", userId).longValue();
        onEdt(() -> {
            JLabel m = (JLabel) find(mf, "fundsMessage");
            JTable h = (JTable) find(mf, "historyTable");
            System.out.println("deposit -> '" + m.getText() + "' muted=" + m.getForeground().equals(Theme.MUTED)
                    + " | history rows=" + h.getRowCount() + " | header: " + label(mf, "balance"));
            for (int r = 0; r < h.getRowCount(); r++) {
                System.out.println("  history " + h.getValueAt(r, 0) + " " + h.getValueAt(r, 1) + " "
                        + h.getValueAt(r, 2) + " " + h.getValueAt(r, 3));
            }
        });
        System.out.println("fund_transfers " + transfersBefore + " -> " + transfersAfter);
        Thread.sleep(1100);

        // Buy 2 AAPL from the Market tab.
        onEdt(() -> tabs.setSelectedIndex(0));
        waitLoaded(mf);
        MarketPanel market = (MarketPanel) find(mf, "market");
        JTable stocks = (JTable) find(mf, "table-STOCK");
        SwingUtilities.invokeLater(() -> market.open(stocks, rowOf(stocks, "AAPL")));
        trade(waitFor(() -> top() instanceof AssetDialog d ? d : null, 5000), "2", "buy");
        Thread.sleep(1100);

        // Sell 1 from the Holdings row (the double-click / Enter path).
        onEdt(() -> tabs.setSelectedIndex(1));
        waitFor(() -> htable.getRowCount() == 1 ? Boolean.TRUE : null, 10000);
        Thread.sleep(500);
        onEdt(() -> System.out.println("after buy: " + row(htable, 0) + " | " + footer(mf)));
        SwingUtilities.invokeLater(() -> holdings.open(0));
        AssetDialog sellDialog = waitFor(() -> top() instanceof AssetDialog d ? d : null, 5000);
        Thread.sleep(1200);
        onEdt(() -> System.out.println("dialog from holdings: " + label(sellDialog, "owned")));
        trade(sellDialog, "1", "sell");
        Thread.sleep(2000);
        onEdt(() -> System.out.println("after sell: " + row(htable, 0) + " | " + footer(mf)));

        BigDecimal buyPrice = decimal(db,
                "SELECT unit_price FROM transactions WHERE user_id = ? AND side = 'BUY' ORDER BY id DESC LIMIT 1",
                userId);
        BigDecimal sellPrice = decimal(db,
                "SELECT unit_price FROM transactions WHERE user_id = ? AND side = 'SELL' ORDER BY id DESC LIMIT 1",
                userId);
        String expectedRealised = Renderers.signedMoney(sellPrice.subtract(buyPrice));
        System.out.println("db buy unit_price=" + buyPrice + " sell unit_price=" + sellPrice
                + " -> expected avg " + Money.formatPrice(buyPrice) + ", realised " + expectedRealised);
        onEdt(() -> {
            BigDecimal qty = (BigDecimal) htable.getValueAt(0, 2);
            BigDecimal avg = (BigDecimal) htable.getValueAt(0, 3);
            System.out.println("CHECK qty==1: " + (qty.compareTo(BigDecimal.ONE) == 0)
                    + " | avg==buy: " + (avg.compareTo(buyPrice) == 0)
                    + " | realised label==expected: " + label(mf, "realised").equals(expectedRealised));
        });
        shoot(mf, "task12-holdings");

        onEdt(() -> tabs.setSelectedIndex(2));
        Thread.sleep(1000);
        onEdt(() -> {
            JTable h = (JTable) find(mf, "historyTable");
            for (int r = 0; r < h.getRowCount(); r++) {
                System.out.println("  funds history " + h.getValueAt(r, 0) + " | " + h.getValueAt(r, 1) + " | "
                        + h.getValueAt(r, 2) + " | " + h.getValueAt(r, 3));
            }
        });
        shoot(mf, "task12-funds");
        onEdt(() -> {
            text(mf, "amount").setText("999999");
            button(mf, "withdraw").doClick();
        });
        waitFor(() -> label(mf, "fundsMessage").isBlank() ? null : Boolean.TRUE, 10000);
        Thread.sleep(500);
        onEdt(() -> {
            JLabel m = (JLabel) find(mf, "fundsMessage");
            System.out.println("withdraw 999999 -> '" + m.getText() + "' loss=" + m.getForeground().equals(Theme.LOSS)
                    + " | withdraw enabled again=" + button(mf, "withdraw").isEnabled());
        });
        shoot(mf, "task12-funds-error");

        BigDecimal balance = balance(db, userId);
        System.out.println("users.balance=" + balance);
        String newest = "SELECT src, balance_after, created_at, id FROM ("
                + "SELECT 'transactions' src, balance_after, created_at, id FROM transactions WHERE user_id = ? "
                + "UNION ALL SELECT 'fund_transfers', balance_after, created_at, id FROM fund_transfers "
                + "WHERE user_id = ?) x ORDER BY created_at DESC LIMIT 3";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(newest)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    System.out.println("  newest " + rs.getString(1) + "#" + rs.getLong(4) + " " + rs.getTimestamp(3)
                            + " balance_after=" + rs.getBigDecimal(2));
                    if (first) {
                        System.out.println("CHECK users.balance == newest balance_after: "
                                + (rs.getBigDecimal(2).compareTo(balance) == 0));
                        first = false;
                    }
                }
            }
        }
        onEdt(() -> System.out.println("header: " + label(mf, "balance") + " | " + footer(mf)));

        // Live AAPL is a weekend close, so both trades above had the same price and realised stayed $0.00. Sell 0.5
        // more through TradingService at buy + $5 (a synthetic quote) to see the footer and colours move.
        Quote base = ctx.marketService.cached("AAPL").orElseThrow();
        Quote higher = new Quote(base.asset(), buyPrice.add(new BigDecimal("5")), base.change(), base.changePercent(),
                Instant.now(), base.source());
        ctx.tradingService.sell(userId, base.asset(), new BigDecimal("0.5"), higher);
        onEdt(mf::tradeCompleted);
        waitFor(() -> label(mf, "realised").equals("+$2.50") ? Boolean.TRUE : null, 10000);
        onEdt(() -> {
            tabs.setSelectedIndex(1);
            System.out.println("after synthetic sell: " + row(htable, 0) + " | " + footer(mf)
                    + " | realised gain colour=" + find(mf, "realised").getForeground().equals(Theme.GAIN));
        });
        shoot(mf, "task12-holdings-realised");
    }

    // ---------------------------------------------------------------- task 17: full manual demo checklist

    /** Every HTTP call fails at once, as with no network (DNS failure / connection refused). */
    private static final HttpFetcher THROWING = url -> {
        throw new IOException("network down (task17)");
    };

    /** The real providers (with their parallel fetch and retry) on top of {@code http}; DB-backed services kept. */
    private static AppContext withFetcher(AppContext c, String key, HttpFetcher http) {
        Clock clock = Clock.systemDefaultZone();
        SnapshotStore snapshot = SnapshotStore.loadDefault();
        MarketDataProvider finnhub = new FinnhubProvider(http, key, clock);
        Map<AssetCategory, MarketDataProvider> providers = new EnumMap<>(AssetCategory.class);
        providers.put(AssetCategory.STOCK, finnhub);
        providers.put(AssetCategory.ETF, finnhub);
        providers.put(AssetCategory.COMMODITY, finnhub);
        providers.put(AssetCategory.CRYPTO, new CoinGeckoProvider(http, clock));
        return new AppContext(c.authService, c.fundsService, c.tradingService, c.portfolioService,
                new MarketService(providers, snapshot, clock), new NewsService(new FinnhubNewsProvider(http, key),
                        snapshot), c.userDao);
    }

    /** Checklist steps 1-7 and 9 against live data: register, deposit, buy x4, partial sell, P&L, bad withdraw, News. */
    private static void task17(AppContext ctx, Database db, String user) throws Exception {
        String pass = "demo17pass";
        System.out.println("STEP 1 register " + user);
        SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
        RegisterDialog reg = waitFor(() -> top() instanceof RegisterDialog d ? d : null, 5000);
        onEdt(() -> {
            text(reg, "fullName").setText("Demo Seventeen");
            text(reg, "username").setText(user);
            text(reg, "password").setText(pass);
            text(reg, "confirm").setText(pass);
            button(reg, "create").doClick();
        });
        waitFor(() -> top() instanceof LoginFrame ? Boolean.TRUE : null, 8000);
        onEdt(() -> System.out.println("  register message: '" + label(top(), "message") + "'"));
        login(user, pass);
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        long userId = ctx.currentUser().id();
        System.out.println("  logged in, user id " + userId + ", users.balance=" + balance(db, userId));
        waitLoaded(mf);
        JTabbedPane tabs = (JTabbedPane) find(mf, "tabs");
        JTabbedPane cats = (JTabbedPane) find(mf, "categories");
        MarketPanel market = (MarketPanel) find(mf, "market");
        HoldingsPanel holdings = (HoldingsPanel) find(mf, "holdings");
        JTable htable = (JTable) find(mf, "holdingsTable");

        System.out.println("STEP 2 deposit 20000");
        onEdt(() -> tabs.setSelectedIndex(2));
        onEdt(() -> {
            text(mf, "amount").setText("20000");
            button(mf, "deposit").doClick();
        });
        waitFor(() -> label(mf, "fundsMessage").isBlank() ? null : Boolean.TRUE, 10000);
        Thread.sleep(800);
        onEdt(() -> System.out.println("  message '" + label(mf, "fundsMessage") + "' | header: "
                + label(mf, "balance")));
        System.out.println("  users.balance=" + balance(db, userId));
        Thread.sleep(1100);

        System.out.println("STEP 3 buy one asset in each category");
        String[][] buys = {{"AAPL", "2"}, {"GLD", "3"}, {"SPY", "1"}, {"ETH", "0.5"}};
        String[] names = {"stocks", "commodities", "etfs", "crypto"};
        onEdt(() -> tabs.setSelectedIndex(0));
        for (int i = 0; i < 4; i++) {
            int idx = i;
            onEdt(() -> cats.setSelectedIndex(idx));
            waitLoaded(mf);
            onEdt(() -> {
                JTable t = (JTable) find(mf, "table-" + market.selected().name());
                System.out.println("  tab " + cats.getTitleAt(idx) + ": rows=" + t.getRowCount() + " | status: "
                        + mf.statusBar().text());
            });
            shoot(mf, "task17-market-" + names[i]);
            JTable t = (JTable) find(mf, "table-" + market.selected().name());
            String sym = buys[i][0];
            SwingUtilities.invokeLater(() -> market.open(t, rowOf(t, sym)));
            AssetDialog d = waitFor(() -> top() instanceof AssetDialog x ? x : null, 5000);
            trade(d, buys[i][1], "buy");
            System.out.println("  bought " + buys[i][1] + " " + sym + ": db row " + lastTrade(db, userId));
            Thread.sleep(1100);
        }

        // Crypto trades 24/7, but CoinGecko only moves its price about once a minute: wait so the sell sees a new one.
        System.out.println("  waiting 65 s for a new crypto price");
        Thread.sleep(65000);
        System.out.println("STEP 4 partially sell: 0.2 of the 0.5 ETH, from the Holdings row");
        onEdt(() -> tabs.setSelectedIndex(1));
        waitFor(() -> htable.getRowCount() == 4 ? Boolean.TRUE : null, 10000);
        Thread.sleep(500);
        SwingUtilities.invokeLater(() -> holdings.open(rowOf(htable, "ETH")));
        AssetDialog sellDialog = waitFor(() -> top() instanceof AssetDialog d ? d : null, 5000);
        Thread.sleep(1200);
        onEdt(() -> System.out.println("  dialog: " + label(sellDialog, "owned")));
        trade(sellDialog, "0.2", "sell");
        System.out.println("  sold: db row " + lastTrade(db, userId));
        Thread.sleep(2000);

        System.out.println("STEP 5 Holdings and realised P&L");
        BigDecimal buyEth = decimal(db, "SELECT unit_price FROM transactions WHERE user_id = ? AND symbol = 'ETH' "
                + "AND side = 'BUY' ORDER BY id DESC LIMIT 1", userId);
        BigDecimal sellEth = decimal(db, "SELECT unit_price FROM transactions WHERE user_id = ? AND symbol = 'ETH' "
                + "AND side = 'SELL' ORDER BY id DESC LIMIT 1", userId);
        String expected = Renderers.signedMoney(Money.cents(sellEth.subtract(buyEth).multiply(new BigDecimal("0.2"))));
        System.out.println("  ETH buy " + buyEth + ", sell " + sellEth + " -> expected realised " + expected);
        onEdt(() -> {
            for (int r = 0; r < htable.getRowCount(); r++) {
                System.out.println("  " + row(htable, r));
            }
            int eth = rowOf(htable, "ETH");
            System.out.println("  " + footer(mf));
            System.out.println("  CHECK ETH qty==0.3: " + (((BigDecimal) htable.getValueAt(eth, 2))
                    .compareTo(new BigDecimal("0.3")) == 0) + " | avg==buy: "
                    + (((BigDecimal) htable.getValueAt(eth, 3)).compareTo(buyEth) == 0)
                    + " | realised label==expected: " + label(mf, "realised").equals(expected));
        });
        shoot(mf, "task17-holdings");

        System.out.println("STEP 6 withdraw more than the balance");
        onEdt(() -> tabs.setSelectedIndex(2));
        Thread.sleep(1000);
        shoot(mf, "task17-funds");
        BigDecimal balBefore = balance(db, userId);
        long transfersBefore = decimal(db, "SELECT COUNT(*) FROM fund_transfers WHERE user_id = ?", userId)
                .longValue();
        onEdt(() -> {
            text(mf, "amount").setText("999999");
            button(mf, "withdraw").doClick();
        });
        waitFor(() -> label(mf, "fundsMessage").equals("Insufficient balance")
                || label(mf, "fundsMessage").startsWith("Withdrew") ? Boolean.TRUE : null, 10000);
        Thread.sleep(500);
        BigDecimal balAfter = balance(db, userId);
        long transfersAfter = decimal(db, "SELECT COUNT(*) FROM fund_transfers WHERE user_id = ?", userId)
                .longValue();
        onEdt(() -> System.out.println("  withdraw 999999 -> '" + label(mf, "fundsMessage") + "' | CHECK exact: "
                + label(mf, "fundsMessage").equals("Insufficient balance")));
        System.out.println("  users.balance " + balBefore + " -> " + balAfter + ", fund_transfers " + transfersBefore
                + " -> " + transfersAfter + " | CHECK unchanged: " + (balBefore.compareTo(balAfter) == 0
                && transfersBefore == transfersAfter));
        shoot(mf, "task17-funds-rejected");

        System.out.println("STEP 7 News");
        onEdt(() -> tabs.setSelectedIndex(3));
        Thread.sleep(200);
        waitFor(() -> find(mf, "newsLoading").isVisible() ? null : Boolean.TRUE, 30000);
        Thread.sleep(500);
        onEdt(() -> {
            JList<?> list = (JList<?>) find(mf, "newsList");
            System.out.println("  news rows=" + list.getModel().getSize() + " | note: '" + label(mf, "newsNote")
                    + "' | status: " + mf.statusBar().text());
            for (int i = 0; i < Math.min(3, list.getModel().getSize()); i++) {
                com.investapp.model.NewsItem n = (com.investapp.model.NewsItem) list.getModel().getElementAt(i);
                System.out.println("    " + n.headline() + " | " + n.source());
            }
        });
        shoot(mf, "task17-news");

        System.out.println("STEP 9 balance check (live part)");
        balanceCheck(db, userId);
    }

    /** SDS M-5 and M-6: a fresh $0 user sees the deposit hint, can still open a dialog, then logs out. */
    private static void task17Zero(String user) throws Exception {
        String pass = "demo17pass";
        SwingUtilities.invokeLater(() -> button(top(), "createAccount").doClick());
        RegisterDialog reg = waitFor(() -> top() instanceof RegisterDialog d ? d : null, 5000);
        onEdt(() -> {
            text(reg, "fullName").setText("Demo Zero");
            text(reg, "username").setText(user);
            text(reg, "password").setText(pass);
            text(reg, "confirm").setText(pass);
            button(reg, "create").doClick();
        });
        waitFor(() -> top() instanceof LoginFrame ? Boolean.TRUE : null, 8000);
        login(user, pass);
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        waitLoaded(mf);
        onEdt(() -> System.out.println("M-6 header: " + label(mf, "balance") + " | funds hint visible="
                + find(mf, "fundsHint").isVisible()));
        shoot(mf, "task17-zero-balance");
        MarketPanel market = (MarketPanel) find(mf, "market");
        JTable stocks = (JTable) find(mf, "table-STOCK");
        SwingUtilities.invokeLater(() -> market.open(stocks, rowOf(stocks, "AAPL")));
        AssetDialog d = waitFor(() -> top() instanceof AssetDialog x ? x : null, 15000);
        Thread.sleep(1000);
        onEdt(() -> System.out.println("M-6 dialog opened: " + d.isShowing() + " | " + label(d, "owned")));
        onEdt(() -> button(d, "close").doClick());
        Thread.sleep(500);
        onEdt(() -> button(mf, "logout").doClick());
        Thread.sleep(800);
        onEdt(() -> System.out.println("M-5 after logout: top=" + top().getClass().getSimpleName()
                + ", main window showing=" + mf.isShowing()));
    }

    /** Checklist step 8 (and 9 again): every HTTP call throws; Refresh shows the snapshot; a trade still works. */
    private static void task17Offline(AppContext ctx, Database db, String user) throws Exception {
        System.out.println("STEP 8 offline: every HttpFetcher call throws");
        login(user, "demo17pass");
        MainFrame mf = waitFor(() -> top() instanceof MainFrame m ? m : null, 8000);
        long userId = ctx.currentUser().id();
        waitLoaded(mf);
        String expectedStatus = StatusBar.snapshotText(ctx.marketService.snapshotTakenOn());
        onEdt(() -> System.out.println("  after login: status '" + mf.statusBar().text() + "'"));
        long t0 = System.nanoTime();
        onEdt(() -> ((AbstractButton) find(mf, "refresh")).doClick());
        Thread.sleep(50);
        waitFor(() -> find(mf, "loading").isVisible() ? null : Boolean.TRUE, 60000);
        long uiMillis = (System.nanoTime() - t0) / 1_000_000;
        Thread.sleep(300);
        onEdt(() -> {
            JTable t = (JTable) find(mf, "table-STOCK");
            System.out.println("  Refresh on Stocks took ~" + uiMillis + " ms (UI, incl. 50 ms poll start) | status '"
                    + mf.statusBar().text() + "' | CHECK == '" + expectedStatus + "': "
                    + mf.statusBar().text().equals(expectedStatus) + " | MSFT row price " + t.getValueAt(rowOf(t,
                            "MSFT"), 2));
        });
        shoot(mf, "task17-offline-status");

        BigDecimal snapMsft = SnapshotStore.loadDefault().quote(com.investapp.model.Assets.bySymbol("MSFT")
                .orElseThrow()).orElseThrow().price();
        JTable stocks = (JTable) find(mf, "table-STOCK");
        MarketPanel market = (MarketPanel) find(mf, "market");
        SwingUtilities.invokeLater(() -> market.open(stocks, rowOf(stocks, "MSFT")));
        AssetDialog d = waitFor(() -> top() instanceof AssetDialog x ? x : null, 15000);
        Thread.sleep(1200);
        onEdt(() -> System.out.println("  dialog price " + label(d, "price") + " | " + label(d, "owned")));
        shoot(d, "task17-offline-dialog");
        trade(d, "1", "buy");
        Thread.sleep(1500);
        BigDecimal unit = decimal(db, "SELECT unit_price FROM transactions WHERE user_id = ? ORDER BY id DESC LIMIT 1",
                userId);
        System.out.println("  bought 1 MSFT offline: db row " + lastTrade(db, userId) + " | snapshot MSFT " + snapMsft
                + " | CHECK unit_price == snapshot: " + (unit.compareTo(snapMsft) == 0));
        JTabbedPane tabs = (JTabbedPane) find(mf, "tabs");
        onEdt(() -> tabs.setSelectedIndex(1));
        Thread.sleep(1500);
        onEdt(() -> System.out.println("  holdings rows=" + ((JTable) find(mf, "holdingsTable")).getRowCount()
                + " | " + footer(mf) + " | status '" + mf.statusBar().text() + "'"));
        shoot(mf, "task17-offline-holdings");
        onEdt(() -> tabs.setSelectedIndex(3));
        Thread.sleep(200);
        waitFor(() -> find(mf, "newsLoading").isVisible() ? null : Boolean.TRUE, 30000);
        Thread.sleep(500);
        onEdt(() -> System.out.println("  offline news rows=" + ((JList<?>) find(mf, "newsList")).getModel().getSize()
                + " | note '" + label(mf, "newsNote") + "' | status '" + mf.statusBar().text() + "'"));
        shoot(mf, "task17-offline-news");

        System.out.println("STEP 9 balance check (final)");
        balanceCheck(db, userId);
    }

    /** Wall time of one Finnhub tab (10 stocks) and of one dialog quote, with failing and with hanging HTTP. */
    private static void task17Timing(String key) throws Exception {
        SnapshotStore snapshot = SnapshotStore.loadDefault();
        com.investapp.model.Asset aapl = com.investapp.model.Assets.bySymbol("AAPL").orElseThrow();
        // A local socket that accepts connections and never answers: the real JdkHttpFetcher then waits for its own
        // 5 s request timeout, as on a network that drops packets. No real outage is involved.
        java.net.ServerSocket hole = new java.net.ServerSocket(0, 200, java.net.InetAddress.getLoopbackAddress());
        List<java.net.Socket> held = new java.util.concurrent.CopyOnWriteArrayList<>();
        Thread acceptor = new Thread(() -> {
            try {
                while (true) {
                    held.add(hole.accept());
                }
            } catch (IOException ignored) {
                // closed
            }
        });
        acceptor.setDaemon(true);
        acceptor.start();
        JdkHttpFetcher jdk = new JdkHttpFetcher();
        String holeUrl = "http://127.0.0.1:" + hole.getLocalPort() + "/quote";
        HttpFetcher hanging = url -> jdk.get(holeUrl);
        Map<String, HttpFetcher> fetchers = new java.util.LinkedHashMap<>();
        fetchers.put("throws immediately", THROWING);
        fetchers.put("hangs until JdkHttpFetcher 5 s timeout", hanging);
        for (Map.Entry<String, HttpFetcher> e : fetchers.entrySet()) {
            Map<AssetCategory, MarketDataProvider> providers = new EnumMap<>(AssetCategory.class);
            providers.put(AssetCategory.STOCK, new FinnhubProvider(e.getValue(), key, Clock.systemDefaultZone()));
            MarketService ms = new MarketService(providers, snapshot, Clock.systemDefaultZone());
            long t0 = System.nanoTime();
            List<Quote> q = ms.quotes(AssetCategory.STOCK, true);
            long tab = (System.nanoTime() - t0) / 1_000_000;
            long t1 = System.nanoTime();
            Quote one = ms.freshQuote(aapl);
            long dialog = (System.nanoTime() - t1) / 1_000_000;
            System.out.println("TIMING " + e.getKey() + ": Stocks tab (10 symbols) " + tab + " ms, " + q.size()
                    + " quotes, all snapshot=" + q.stream().allMatch(x -> x.source()
                            == com.investapp.model.PriceSource.SNAPSHOT) + " | dialog freshQuote(AAPL) " + dialog
                    + " ms, source " + one.source());
        }
        System.out.println("hanging connections accepted: " + held.size());
        hole.close();
    }

    /** users.balance must equal balance_after of the newest row across transactions and fund_transfers. */
    private static void balanceCheck(Database db, long userId) throws Exception {
        BigDecimal balance = balance(db, userId);
        System.out.println("  users.balance=" + balance);
        String newest = "SELECT src, balance_after, created_at, id FROM ("
                + "SELECT 'transactions' src, balance_after, created_at, id FROM transactions WHERE user_id = ? "
                + "UNION ALL SELECT 'fund_transfers', balance_after, created_at, id FROM fund_transfers "
                + "WHERE user_id = ?) x ORDER BY created_at DESC LIMIT 3";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(newest)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                boolean first = true;
                while (rs.next()) {
                    System.out.println("  newest " + rs.getString(1) + "#" + rs.getLong(4) + " " + rs.getTimestamp(3)
                            + " balance_after=" + rs.getBigDecimal(2));
                    if (first) {
                        System.out.println("  CHECK users.balance == newest balance_after: "
                                + (rs.getBigDecimal(2).compareTo(balance) == 0));
                        first = false;
                    }
                }
            }
        }
    }

    private static String lastTrade(Database db, long userId) throws Exception {
        String sql = "SELECT id, side, symbol, category, quantity, unit_price, total, balance_after, created_at "
                + "FROM transactions WHERE user_id = ? ORDER BY id DESC LIMIT 1";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return "#" + rs.getLong(1) + " " + rs.getString(2) + " " + rs.getBigDecimal(5).stripTrailingZeros()
                        .toPlainString() + " " + rs.getString(3) + " (" + rs.getString(4) + ") @ " + rs.getBigDecimal(6)
                        + " total " + rs.getBigDecimal(7) + " balance_after " + rs.getBigDecimal(8) + " at "
                        + rs.getTimestamp(9);
            }
        }
    }

    /** Types {@code qty} in an open asset dialog, presses Buy or Sell, confirms, and dismisses the success message. */
    private static void trade(AssetDialog dialog, String qty, String side) throws Exception {
        Thread.sleep(800);
        onEdt(() -> {
            text(dialog, "quantity").setText(qty);
            button(dialog, side).doClick();
        });
        JOptionPane confirm = waitFor(UiPreview::optionPane, 15000);
        answer(confirm, JOptionPane.YES_OPTION, "confirm");
        JOptionPane success = waitFor(() -> {
            JOptionPane p = optionPane();
            return p != null && p != confirm ? p : null;
        }, 15000);
        answer(success, JOptionPane.OK_OPTION, "success");
        waitFor(() -> dialog.isDisplayable() ? null : Boolean.TRUE, 5000);
    }

    private static String row(JTable t, int r) {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < t.getColumnCount(); c++) {
            sb.append(c == 0 ? "" : ", ").append(t.getColumnName(c)).append('=').append(t.getValueAt(r, c));
        }
        return sb.toString();
    }

    private static String footer(Container root) {
        return "Invested " + label(root, "invested") + ", Current value " + label(root, "currentValue")
                + ", Unrealised " + label(root, "unrealised") + ", Realised " + label(root, "realised")
                + ", Cash " + label(root, "cash");
    }

    private static void login(String user, String pass) throws Exception {
        onEdt(() -> {
            Window w = top();
            text(w, "username").setText(user);
            text(w, "password").setText(pass);
            button(w, "login").doClick();
        });
    }

    private static String label(Container root, String name) {
        return ((JLabel) find(root, name)).getText();
    }

    private static void waitLoaded(MainFrame mf) throws Exception {
        Thread.sleep(200);
        waitFor(() -> find(mf, "loading").isVisible() ? null : Boolean.TRUE, 30000);
        Thread.sleep(300);
    }

    private static int rowOf(JTable t, String symbol) {
        for (int r = 0; r < t.getRowCount(); r++) {
            if (symbol.equals(t.getValueAt(r, 0))) {
                return r;
            }
        }
        throw new IllegalStateException(symbol + " not in table");
    }

    private static JOptionPane optionPane() {
        List<JOptionPane> panes = optionPanes();
        return panes.isEmpty() ? null : panes.get(panes.size() - 1);
    }

    private static List<JOptionPane> optionPanes() {
        List<JOptionPane> out = new ArrayList<>();
        for (Window w : Window.getWindows()) {
            if (w instanceof JDialog d && d.isShowing() && d.getContentPane().getComponentCount() > 0
                    && d.getContentPane().getComponent(0) instanceof JOptionPane p) {
                out.add(p);
            }
        }
        return out;
    }

    private static void answer(JOptionPane pane, int value, String label) throws Exception {
        onEdt(() -> {
            System.out.println(label + ": " + pane.getMessage());
            pane.setValue(value);
        });
    }

    /** Polls {@code probe} on the EDT until it returns non-null. */
    private static <T> T waitFor(Supplier<T> probe, long timeoutMs) throws Exception {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            AtomicReference<T> hit = new AtomicReference<>();
            onEdt(() -> hit.set(probe.get()));
            if (hit.get() != null) {
                return hit.get();
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("timed out waiting");
    }

    private static void shoot(Window w, String name) throws Exception {
        AtomicReference<Rectangle> bounds = new AtomicReference<>();
        onEdt(() -> {
            w.toFront();
            bounds.set(w.getBounds());
        });
        Thread.sleep(400);
        File f = new File(shots, name + ".png");
        if (Boolean.getBoolean("shoot.paint")) {
            // Paint the window's own Swing content: immune to other windows (e.g. an OS prompt) covering it.
            AtomicReference<java.awt.image.BufferedImage> img = new AtomicReference<>();
            onEdt(() -> {
                javax.swing.JRootPane root = ((javax.swing.RootPaneContainer) w).getRootPane();
                java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(root.getWidth(), root.getHeight(),
                        java.awt.image.BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g = b.createGraphics();
                root.paint(g);
                g.dispose();
                img.set(b);
            });
            ImageIO.write(img.get(), "png", f);
        } else {
            ImageIO.write(new Robot().createScreenCapture(bounds.get()), "png", f);
        }
        System.out.println("screenshot " + f.getAbsolutePath());
    }

    private static int listenerCount(MarketService m) throws Exception {
        Field f = MarketService.class.getDeclaredField("listeners");
        f.setAccessible(true);
        return ((List<?>) f.get(m)).size();
    }

    private static long count(Database db, long userId) throws Exception {
        return decimal(db, "SELECT COUNT(*) FROM transactions WHERE user_id = ?", userId).longValue();
    }

    private static BigDecimal balance(Database db, long userId) throws Exception {
        return decimal(db, "SELECT balance FROM users WHERE id = ?", userId);
    }

    private static BigDecimal decimal(Database db, String sql, long userId) throws Exception {
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getBigDecimal(1);
            }
        }
    }

    private static Window top() {
        Window best = null;
        for (Window w : Window.getWindows()) {
            if (w.isShowing() && (best == null || w.getOwner() == best)) {
                best = w;
            }
        }
        return best;
    }

    private static JTextComponent text(Container root, String name) {
        return (JTextComponent) find(root, name);
    }

    private static AbstractButton button(Container root, String name) {
        return (AbstractButton) find(root, name);
    }

    private static Component find(Container root, String name) {
        for (Component c : root.getComponents()) {
            if (name.equals(c.getName())) {
                return c;
            }
            if (c instanceof Container inner) {
                Component hit = find(inner, name);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    private static void onEdt(Runnable r) throws Exception {
        SwingUtilities.invokeAndWait(r);
    }
}
