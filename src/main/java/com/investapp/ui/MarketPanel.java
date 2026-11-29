package com.investapp.ui;

import com.investapp.model.AssetCategory;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import com.investapp.model.User;
import com.investapp.service.PriceListener;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;

/** Market tab: one price table per category, a Refresh button, and the entry point to the asset dialog. */
public class MarketPanel extends JPanel implements PriceListener {
    static final String FUNDS_HINT = "Deposit funds in the Funds tab to start trading.";

    /** Tab order and labels as the user sees them (differs from the enum order). */
    private static final AssetCategory[] TABS = {
        AssetCategory.STOCK, AssetCategory.COMMODITY, AssetCategory.ETF, AssetCategory.CRYPTO
    };
    private static final String[] TAB_LABELS = {"Stocks", "Commodities", "ETFs", "Crypto"};

    private final AppContext ctx;
    private final MainFrame frame;
    private final JTabbedPane categories = new JTabbedPane();
    private final Map<AssetCategory, QuoteTableModel> models = new EnumMap<>(AssetCategory.class);
    private final Map<AssetCategory, JTable> tables = new EnumMap<>(AssetCategory.class);
    private final JLabel fundsHint = new JLabel(FUNDS_HINT);
    private final JLabel loading = new JLabel("Loading…");
    private final JButton refresh = new JButton("Refresh");
    private int running;
    private volatile boolean detached;

    public MarketPanel(AppContext ctx, MainFrame frame) {
        super(new BorderLayout(0, Theme.GAP / 2));
        this.ctx = ctx;
        this.frame = frame;
        setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, Theme.GAP, 0));
        setName("market");
        categories.setName("categories");
        refresh.setName("refresh");
        loading.setName("loading");
        fundsHint.setName("fundsHint");

        add(buildTop(), BorderLayout.NORTH);
        for (int i = 0; i < TABS.length; i++) {
            categories.addTab(TAB_LABELS[i], buildTable(TABS[i]));
        }
        add(categories, BorderLayout.CENTER);

        categories.addChangeListener(e -> load(selected(), false));
        refresh.addActionListener(e -> load(selected(), true));
        ctx.marketService.addListener(this);
        balanceChanged(ctx.currentUser());
        load(selected(), false); // a ChangeListener does not fire for the initial tab
    }

    /** Stops listening for prices. Called when the main window closes. */
    public void detach() {
        detached = true;
        ctx.marketService.removeListener(this);
    }

    /** Shows the funding hint while the balance is $0.00. Call on the EDT. */
    public void balanceChanged(User user) {
        fundsHint.setVisible(user != null && user.balance().signum() == 0);
    }

    /** Called by MarketService, usually on a background thread. */
    @Override
    public void pricesUpdated(AssetCategory category, List<Quote> quotes) {
        if (detached) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            QuoteTableModel model = models.get(category);
            if (!detached && model != null) {
                model.merge(quotes);
            }
        });
    }

    AssetCategory selected() {
        return TABS[categories.getSelectedIndex()];
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new BorderLayout());
        fundsHint.setForeground(Theme.MUTED);
        top.add(fundsHint, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        loading.setForeground(Theme.MUTED);
        loading.setVisible(false);
        right.add(loading);
        right.add(Box.createHorizontalStrut(Theme.GAP));
        right.add(refresh);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private JComponent buildTable(AssetCategory category) {
        QuoteTableModel model = new QuoteTableModel();
        JTable table = new JTable(model);
        table.setName("table-" + category.name());
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);

        TableColumnModel cols = table.getColumnModel();
        cols.getColumn(0).setPreferredWidth(90);
        cols.getColumn(1).setPreferredWidth(280);
        cols.getColumn(2).setCellRenderer(Renderers.price());
        cols.getColumn(3).setCellRenderer(Renderers.pnlPrice());
        cols.getColumn(4).setCellRenderer(Renderers.pnlPercent());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int row = table.rowAtPoint(e.getPoint());
                    if (row >= 0) {
                        open(table, row);
                    }
                }
            }
        });
        // JTable binds Enter to "next row" in the ancestor map; make it open the row instead.
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(enter, "openAsset");
        table.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "openAsset");
        table.getActionMap().put("openAsset", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                int row = table.getSelectedRow();
                if (row >= 0) {
                    open(table, row);
                }
            }
        });

        models.put(category, model);
        tables.put(category, table);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(Theme.line(1, 1, 1, 1));
        return scroll;
    }

    /** Opens the asset dialog for the given view row (test-visible for the preview driver). */
    void open(JTable table, int viewRow) {
        Quote quote = ((QuoteTableModel) table.getModel()).quoteAt(table.convertRowIndexToModel(viewRow));
        new AssetDialog(ctx, frame, quote).setVisible(true);
    }

    private void load(AssetCategory category, boolean force) {
        setLoading(+1);
        new SwingWorker<List<Quote>, Void>() {
            @Override
            protected List<Quote> doInBackground() {
                return ctx.marketService.quotes(category, force);
            }

            @Override
            protected void done() {
                setLoading(-1);
                if (detached || !isDisplayable()) {
                    return;
                }
                try {
                    List<Quote> quotes = get();
                    models.get(category).merge(quotes);
                    if (category == selected()) {
                        showSource(quotes);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(MarketPanel.this, e, null);
                }
            }
        }.execute();
    }

    private void showSource(List<Quote> quotes) {
        boolean anySnapshot = quotes.stream().anyMatch(q -> q.source() == PriceSource.SNAPSHOT);
        if (anySnapshot) {
            frame.showSnapshot(ctx.marketService.snapshotTakenOn());
        } else {
            Instant latest = quotes.stream().map(Quote::asOf).max(Instant::compareTo).orElse(Instant.now());
            frame.showLive(latest);
        }
    }

    private void setLoading(int delta) {
        running += delta;
        loading.setVisible(running > 0);
        refresh.setEnabled(running == 0);
    }

    /** Read-only rows of quotes, patched in place by symbol when new prices arrive. */
    static final class QuoteTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"Symbol", "Name", "Price", "Change", "%Chg"};
        private final List<Quote> rows = new ArrayList<>();

        void merge(List<Quote> quotes) {
            for (Quote q : quotes) {
                int i = indexOf(q.asset().symbol());
                if (i >= 0) {
                    rows.set(i, q);
                    fireTableRowsUpdated(i, i);
                } else {
                    rows.add(q);
                    fireTableRowsInserted(rows.size() - 1, rows.size() - 1);
                }
            }
        }

        Quote quoteAt(int row) {
            return rows.get(row);
        }

        private int indexOf(String symbol) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).asset().symbol().equals(symbol)) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Object getValueAt(int row, int column) {
            Quote q = rows.get(row);
            return switch (column) {
                case 0 -> q.asset().symbol();
                case 1 -> q.asset().name();
                case 2 -> q.price();
                case 3 -> q.change();
                default -> q.changePercent();
            };
        }
    }
}
