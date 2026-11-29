package com.investapp.ui;

import com.investapp.model.User;
import com.investapp.util.Money;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/** Main window: header with the user and balance, the four tabs, and the status bar. */
public class MainFrame extends JFrame {
    private final AppContext ctx;
    private final JLabel userLabel = new JLabel();
    private final JLabel balanceLabel = new JLabel();
    private final JButton logoutButton = new JButton("Log out");
    private final JTabbedPane tabs = new JTabbedPane();
    private final StatusBar statusBar = new StatusBar();
    private MarketPanel marketPanel;
    private HoldingsPanel holdingsPanel;
    private FundsPanel fundsPanel;
    private NewsPanel newsPanel;

    public MainFrame(AppContext ctx) {
        super("Investment Tracker");
        this.ctx = ctx;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        balanceLabel.setName("balance");
        logoutButton.setName("logout");

        JPanel root = new JPanel(new BorderLayout());
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildTabs(), BorderLayout.CENTER);
        root.add(statusBar, BorderLayout.SOUTH);
        setContentPane(root);

        logoutButton.addActionListener(e -> logout());
        tabs.setName("tabs");
        marketPanel = new MarketPanel(ctx, this);
        holdingsPanel = new HoldingsPanel(ctx, this);
        fundsPanel = new FundsPanel(ctx, this);
        setTab(0, marketPanel);
        setTab(1, holdingsPanel);
        setTab(2, fundsPanel);
        newsPanel = new NewsPanel(ctx, this);
        setTab(3, newsPanel);
        // Headlines are fetched the first time the News tab is opened, not at login.
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() == newsPanel) {
                newsPanel.loadOnce();
            }
        });
        showBalance(ctx.currentUser());
        // Start keyboard focus on the tabs rather than on Log out, the first focusable component.
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                tabs.requestFocusInWindow();
            }
        });

        setMinimumSize(new Dimension(900, 600));
        setSize(1100, 720);
        setLocationRelativeTo(null);
    }

    /** Re-reads the balance from the database in the background and updates the header. */
    public void refreshBalance() {
        new SwingWorker<User, Void>() {
            @Override
            protected User doInBackground() {
                return ctx.refreshUser();
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return; // logged out while the read was running
                }
                try {
                    showBalance(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(MainFrame.this, e, null);
                }
            }
        }.execute();
    }

    /** Called after a buy or sell succeeds: re-reads the balance, the Holdings tab and the Funds history. */
    public void tradeCompleted() {
        refreshBalance();
        holdingsPanel.reload();
        fundsPanel.reload();
    }

    public StatusBar statusBar() {
        return statusBar;
    }

    /** Safe to call from any thread: the status bar is updated on the EDT. */
    public void showLive(Instant updatedAt) {
        onEdt(() -> statusBar.showLive(updatedAt));
    }

    /** Safe to call from any thread: the status bar is updated on the EDT. */
    public void showSnapshot(LocalDate takenOn) {
        onEdt(() -> statusBar.showSnapshot(takenOn));
    }

    /** Unregisters the tabs' price listeners as well, so logging out and in again doesn't pile them up. */
    @Override
    public void dispose() {
        if (marketPanel != null) {
            marketPanel.detach();
        }
        if (holdingsPanel != null) {
            holdingsPanel.detach();
        }
        super.dispose();
    }

    private static void onEdt(Runnable r) {
        if (SwingUtilities.isEventDispatchThread()) {
            r.run();
        } else {
            SwingUtilities.invokeLater(r);
        }
    }

    /** Replaces the content of the tab at {@code index} (used by later panels). */
    void setTab(int index, JComponent content) {
        tabs.setComponentAt(index, content);
    }

    private JPanel buildHeader() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.PANEL);
        header.setBorder(BorderFactory.createCompoundBorder(
                Theme.line(0, 0, 1, 0),
                BorderFactory.createEmptyBorder(Theme.GAP * 3 / 4, Theme.GAP * 3 / 2, Theme.GAP * 3 / 4, Theme.GAP)));

        JLabel appName = Theme.style(new JLabel("Investment Tracker"), "h3");
        header.add(appName, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        userLabel.setForeground(Theme.MUTED);
        Theme.style(balanceLabel, "large");
        right.add(userLabel);
        right.add(Box.createHorizontalStrut(Theme.GAP * 2));
        right.add(balanceLabel);
        right.add(Box.createHorizontalStrut(Theme.GAP * 2));
        right.add(logoutButton);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JTabbedPane buildTabs() {
        tabs.setBorder(BorderFactory.createEmptyBorder(Theme.GAP / 2, Theme.GAP, 0, Theme.GAP));
        tabs.addTab("Market", placeholder("Prices for stocks, commodities, ETFs and crypto will appear here."));
        tabs.addTab("Holdings", placeholder("Your holdings and profit or loss will appear here."));
        tabs.addTab("Funds", placeholder("Deposits, withdrawals and their history will appear here."));
        tabs.addTab("News", placeholder("The latest market headlines will appear here."));
        return tabs;
    }

    private static JPanel placeholder(String text) {
        JPanel p = new JPanel(new GridBagLayout());
        JLabel l = new JLabel(text);
        l.setForeground(Theme.MUTED);
        p.add(l);
        return p;
    }

    private void showBalance(User user) {
        if (marketPanel != null) {
            marketPanel.balanceChanged(user);
        }
        if (holdingsPanel != null) {
            holdingsPanel.balanceChanged(user);
        }
        if (user == null) {
            userLabel.setText("");
            balanceLabel.setText("");
            return;
        }
        userLabel.setText(user.username());
        balanceLabel.setText("Balance " + Money.format(user.balance()));
    }

    private void logout() {
        ctx.setCurrentUser(null);
        dispose();
        new LoginFrame(ctx).setVisible(true);
    }
}
