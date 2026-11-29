package com.investapp.ui;

import com.investapp.Main;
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
 * register-mismatch | register-and-login | main | logout | market | snapshot | crypto | task12 | news | news-snapshot. For
 * market/snapshot/task12/news the second argument is the screenshot directory; snapshot runs with every price provider
 * failing, as if offline. task12 registers a fresh user (third argument, default preview12) and runs the Holdings/Funds
 * checks. news opens the News tab; news-snapshot does the same with only the news provider failing.
 */
public final class UiPreview {
    private static File shots;

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "main";
        SwingUtilities.invokeAndWait(Theme::install);
        AppConfig config = AppConfig.load(Path.of("config.properties"));
        Database db = new Database(config.dbUrl(), config.dbUser(), config.dbPassword());
        AppContext real = Main.buildContext(config, db);
        AppContext ctx = switch (mode) {
            case "snapshot" -> offline(real);
            case "news-snapshot" -> newsOffline(real);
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
        ImageIO.write(new Robot().createScreenCapture(bounds.get()), "png", f);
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
