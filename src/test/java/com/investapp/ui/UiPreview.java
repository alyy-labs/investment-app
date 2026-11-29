package com.investapp.ui;

import com.investapp.Main;
import com.investapp.api.MarketDataProvider;
import com.investapp.api.SnapshotStore;
import com.investapp.dao.Database;
import com.investapp.model.AssetCategory;
import com.investapp.service.MarketService;
import com.investapp.util.AppConfig;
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
import javax.swing.JOptionPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;

/**
 * Dev-only launcher for screenshot checks (test scope, never shipped). It drives the real windows by component
 * name, the way a user would type and click. Usage (exec:java, classpathScope=test): mode = login-error |
 * register-mismatch | register-and-login | main | logout | market | snapshot | crypto. For market/snapshot the second argument
 * is the screenshot directory; snapshot runs with every price provider failing, as if offline.
 */
public final class UiPreview {
    private static File shots;

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "main";
        SwingUtilities.invokeAndWait(Theme::install);
        AppConfig config = AppConfig.load(Path.of("config.properties"));
        Database db = new Database(config.dbUrl(), config.dbUser(), config.dbPassword());
        AppContext real = Main.buildContext(config, db);
        AppContext ctx = mode.equals("snapshot") ? offline(real) : real;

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
