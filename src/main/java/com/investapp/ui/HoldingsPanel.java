package com.investapp.ui;

import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.Holding;
import com.investapp.model.HoldingValuation;
import com.investapp.model.PortfolioSummary;
import com.investapp.model.Quote;
import com.investapp.model.User;
import com.investapp.service.PortfolioService;
import com.investapp.service.PriceListener;
import com.investapp.util.Money;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;

/** Holdings tab: what the user owns at current prices, with a totals footer. Prices follow the market listener. */
public class HoldingsPanel extends JPanel implements PriceListener {
    static final String EMPTY_TEXT = "You don't own any assets yet.";

    private final AppContext ctx;
    private final MainFrame frame;
    private final HoldingsTableModel model = new HoldingsTableModel();
    private final JTable table = new JTable(model);
    private final CardLayout cards = new CardLayout();
    private final JPanel center = new JPanel(cards);
    private final JLabel invested = new JLabel();
    private final JLabel currentValue = new JLabel();
    private final JLabel unrealised = new JLabel();
    private final JLabel realised = new JLabel();
    private final JLabel cash = new JLabel();
    private BigDecimal realisedPnl;
    private int loadSeq;
    private boolean opening;
    private volatile boolean detached;

    public HoldingsPanel(AppContext ctx, MainFrame frame) {
        super(new BorderLayout(0, Theme.GAP));
        this.ctx = ctx;
        this.frame = frame;
        setName("holdings");
        setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, Theme.GAP, 0));
        table.setName("holdingsTable");
        invested.setName("invested");
        currentValue.setName("currentValue");
        unrealised.setName("unrealised");
        realised.setName("realised");
        cash.setName("cash");

        center.add(buildTable(), "table");
        center.add(buildEmpty(), "empty");
        add(center, BorderLayout.CENTER);
        add(buildFooter(), BorderLayout.SOUTH);

        ctx.marketService.addListener(this);
        balanceChanged(ctx.currentUser());
        showTotals();
        reload();
    }

    /** Stops listening for prices. Called when the main window closes. */
    public void detach() {
        detached = true;
        ctx.marketService.removeListener(this);
    }

    /** Re-reads the holdings from the trade history and prices them. Call on the EDT after any trade. */
    public void reload() {
        User user = ctx.currentUser();
        if (user == null || detached) {
            return;
        }
        int seq = ++loadSeq;
        new SwingWorker<Loaded, Void>() {
            @Override
            protected Loaded doInBackground() {
                PortfolioSummary summary = ctx.portfolioService.summarize(user.id());
                return new Loaded(summary, pricesFor(summary.holdings()));
            }

            @Override
            protected void done() {
                if (detached || !isDisplayable() || seq != loadSeq) {
                    return; // logged out, or a newer reload has been started
                }
                try {
                    Loaded loaded = get();
                    model.setRows(loaded.summary().holdings(), loaded.quotes());
                    realisedPnl = loaded.summary().realizedPnl();
                    cards.show(center, model.getRowCount() == 0 ? "empty" : "table");
                    showTotals();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(HoldingsPanel.this, e, null);
                }
            }
        }.execute();
    }

    /** Updates the Cash figure. Called by MainFrame whenever the header balance changes. Call on the EDT. */
    public void balanceChanged(User user) {
        cash.setText(user == null ? "" : Money.format(user.balance()));
    }

    /** Patches the prices of rows already shown. Called by MarketService, usually on a background thread. */
    @Override
    public void pricesUpdated(AssetCategory category, List<Quote> quotes) {
        if (detached) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            if (!detached && model.mergeQuotes(quotes)) {
                showTotals();
            }
        });
    }

    /** Cached prices for every holding; a category with any price missing is loaded once. Blocks. */
    private Map<String, Quote> pricesFor(List<Holding> holdings) {
        Set<AssetCategory> missing = EnumSet.noneOf(AssetCategory.class);
        for (Holding h : holdings) {
            if (ctx.marketService.cached(h.symbol()).isEmpty()) {
                missing.add(h.category());
            }
        }
        for (AssetCategory category : missing) {
            try {
                ctx.marketService.quotes(category, false);
            } catch (RuntimeException e) {
                // leave those rows unpriced rather than failing the whole tab
            }
        }
        Map<String, Quote> prices = new HashMap<>();
        for (Holding h : holdings) {
            ctx.marketService.cached(h.symbol()).ifPresent(q -> prices.put(h.symbol(), q));
        }
        return prices;
    }

    private JComponent buildTable() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);

        TableColumnModel cols = table.getColumnModel();
        cols.getColumn(0).setPreferredWidth(80);
        cols.getColumn(1).setPreferredWidth(240);
        cols.getColumn(2).setCellRenderer(Renderers.quantity());
        cols.getColumn(3).setCellRenderer(Renderers.price());
        cols.getColumn(4).setCellRenderer(Renderers.price());
        cols.getColumn(5).setCellRenderer(Renderers.money());
        cols.getColumn(6).setCellRenderer(Renderers.pnl());
        cols.getColumn(7).setCellRenderer(Renderers.pnlPercent());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) {
                    int row = table.rowAtPoint(e.getPoint());
                    if (row >= 0) {
                        open(row);
                    }
                }
            }
        });
        // Same as the Market tables: Enter opens the selected row instead of moving to the next one.
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(enter, "openAsset");
        table.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "openAsset");
        table.getActionMap().put("openAsset", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                int row = table.getSelectedRow();
                if (row >= 0) {
                    open(row);
                }
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(Theme.line(1, 1, 1, 1));
        return scroll;
    }

    private JPanel buildEmpty() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Theme.PANEL);
        p.setBorder(Theme.line(1, 1, 1, 1));
        JLabel l = new JLabel(EMPTY_TEXT);
        l.setName("holdingsEmpty");
        l.setForeground(Theme.MUTED);
        p.add(l);
        return p;
    }

    private JPanel buildFooter() {
        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        addFigure(footer, "Invested", invested);
        addFigure(footer, "Current value", currentValue);
        addFigure(footer, "Unrealised P&L", unrealised);
        addFigure(footer, "Realised P&L", realised);
        addFigure(footer, "Cash", cash);
        return footer;
    }

    private static void addFigure(JPanel footer, String name, JLabel value) {
        if (footer.getComponentCount() > 0) {
            footer.add(Box.createHorizontalStrut(Theme.GAP * 5 / 2));
        }
        JLabel label = new JLabel(name);
        label.setForeground(Theme.MUTED);
        footer.add(label);
        footer.add(Box.createHorizontalStrut(Theme.GAP / 2));
        footer.add(value);
    }

    private void showTotals() {
        Totals t = totals(model.rows());
        invested.setText(Money.format(t.invested()));
        currentValue.setText(t.complete() ? Money.format(t.value()) : "–");
        if (t.complete()) {
            showPnl(unrealised, t.unrealised());
        } else {
            unrealised.setForeground(Theme.TEXT);
            unrealised.setText("–");
        }
        if (realisedPnl == null) {
            realised.setText("…");
        } else {
            showPnl(realised, realisedPnl);
        }
    }

    private static void showPnl(JLabel label, BigDecimal amount) {
        int sign = Money.cents(amount).signum();
        label.setForeground(sign > 0 ? Theme.GAIN : sign < 0 ? Theme.LOSS : Theme.TEXT);
        label.setText(Renderers.signedMoney(amount));
    }

    /** Opens the asset dialog for a view row (test-visible for the preview driver). */
    void open(int viewRow) {
        if (opening) {
            return;
        }
        Row row = model.rows().get(table.convertRowIndexToModel(viewRow));
        if (row.quote() != null) {
            new AssetDialog(ctx, frame, row.quote()).setVisible(true);
            return;
        }
        // No price yet (e.g. the provider and the snapshot both failed earlier): fetch one first.
        Asset asset = Assets.bySymbol(row.holding().symbol()).orElse(null);
        if (asset == null) {
            return;
        }
        opening = true;
        new SwingWorker<Quote, Void>() {
            @Override
            protected Quote doInBackground() {
                return ctx.marketService.freshQuote(asset);
            }

            @Override
            protected void done() {
                opening = false;
                if (detached || !isDisplayable()) {
                    return;
                }
                try {
                    new AssetDialog(ctx, frame, get()).setVisible(true);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(HoldingsPanel.this, e, null);
                }
            }
        }.execute();
    }

    /**
     * Footer totals. Invested is the cost of what is still held (qty × average cost); Unrealised is the sum of the
     * rows' P&L, so it matches the table. Value and Unrealised are only {@code complete} when every row has a price.
     */
    static Totals totals(List<Row> rows) {
        BigDecimal invested = BigDecimal.ZERO;
        BigDecimal value = BigDecimal.ZERO;
        BigDecimal unrealised = BigDecimal.ZERO;
        boolean complete = true;
        for (Row r : rows) {
            invested = invested.add(r.holding().quantity().multiply(r.holding().averageCost()));
            if (r.valuation() == null) {
                complete = false;
            } else {
                value = value.add(r.valuation().value());
                unrealised = unrealised.add(r.valuation().pnl());
            }
        }
        return new Totals(Money.cents(invested), Money.cents(value), Money.cents(unrealised), complete);
    }

    record Totals(BigDecimal invested, BigDecimal value, BigDecimal unrealised, boolean complete) {}

    private record Loaded(PortfolioSummary summary, Map<String, Quote> quotes) {}

    /** One holding and its latest price (null until one is known). */
    record Row(Holding holding, Quote quote, HoldingValuation valuation) {
        static Row of(Holding h, Quote q) {
            return new Row(h, q, q == null ? null : PortfolioService.value(h, q));
        }
    }

    /** Read-only rows of holdings; prices are patched in place by symbol. */
    static final class HoldingsTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"Symbol", "Name", "Qty", "Avg Cost", "Price", "Value", "P&L", "P&L %"};
        private final List<Row> rows = new ArrayList<>();

        void setRows(List<Holding> holdings, Map<String, Quote> quotes) {
            rows.clear();
            for (Holding h : holdings) {
                rows.add(Row.of(h, quotes.get(h.symbol())));
            }
            fireTableDataChanged();
        }

        /** Returns true if any row changed. */
        boolean mergeQuotes(List<Quote> quotes) {
            boolean changed = false;
            for (Quote q : quotes) {
                for (int i = 0; i < rows.size(); i++) {
                    Row r = rows.get(i);
                    if (r.holding().symbol().equals(q.asset().symbol())) {
                        rows.set(i, Row.of(r.holding(), q));
                        fireTableRowsUpdated(i, i);
                        changed = true;
                    }
                }
            }
            return changed;
        }

        List<Row> rows() {
            return rows;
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
            Row r = rows.get(row);
            HoldingValuation v = r.valuation();
            return switch (column) {
                case 0 -> r.holding().symbol();
                case 1 -> r.holding().name();
                case 2 -> r.holding().quantity();
                case 3 -> r.holding().averageCost();
                case 4 -> r.quote() == null ? null : r.quote().price();
                case 5 -> v == null ? null : v.value();
                case 6 -> v == null ? null : v.pnl();
                default -> v == null ? null : v.pnlPercent();
            };
        }
    }
}
