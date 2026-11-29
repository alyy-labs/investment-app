package com.investapp.ui;

import com.investapp.model.BalanceChange;
import com.investapp.model.FundTransfer;
import com.investapp.model.TransferType;
import com.investapp.model.User;
import com.investapp.util.InputParser;
import com.investapp.util.Money;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.TableColumnModel;

/** Funds tab: deposit or withdraw virtual cash, and the history of every balance change (transfers and trades). */
public class FundsPanel extends JPanel {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final AppContext ctx;
    private final MainFrame frame;
    private final JTextField amount = new JTextField();
    private final JButton depositButton = new JButton("Deposit");
    private final JButton withdrawButton = new JButton("Withdraw");
    private final JLabel message = new JLabel(" ");
    private final HistoryTableModel model = new HistoryTableModel();
    private final JTable table = new JTable(model);
    private boolean busy;
    private int loadSeq;

    public FundsPanel(AppContext ctx, MainFrame frame) {
        super(new BorderLayout(0, Theme.GAP));
        this.ctx = ctx;
        this.frame = frame;
        setName("funds");
        setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, Theme.GAP, 0));
        amount.setName("amount");
        depositButton.setName("deposit");
        withdrawButton.setName("withdraw");
        message.setName("fundsMessage");
        table.setName("historyTable");

        add(buildForm(), BorderLayout.NORTH);
        add(buildTable(), BorderLayout.CENTER);

        depositButton.addActionListener(e -> submit(TransferType.DEPOSIT));
        withdrawButton.addActionListener(e -> submit(TransferType.WITHDRAWAL));
        amount.addActionListener(e -> submit(TransferType.DEPOSIT)); // Enter in the field = the primary action
        reload();
    }

    /** Re-reads the balance history (transfers and trades) in the background. Call on the EDT. */
    public void reload() {
        User user = ctx.currentUser();
        if (user == null) {
            return;
        }
        int seq = ++loadSeq;
        new SwingWorker<List<BalanceChange>, Void>() {
            @Override
            protected List<BalanceChange> doInBackground() {
                return ctx.fundsService.balanceHistory(user.id());
            }

            @Override
            protected void done() {
                if (!isDisplayable() || seq != loadSeq) {
                    return;
                }
                try {
                    model.setRows(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(FundsPanel.this, e, null);
                }
            }
        }.execute();
    }

    static String successText(TransferType type, BigDecimal amount) {
        return (type == TransferType.DEPOSIT ? "Deposited " : "Withdrew ") + Money.format(amount);
    }

    static String dateText(LocalDateTime at) {
        return at == null ? "" : DATE.format(at);
    }

    private JPanel buildForm() {
        JPanel top = new JPanel(new BorderLayout(0, Theme.GAP / 3));
        JLabel label = new JLabel("Amount");
        label.setForeground(Theme.MUTED);
        label.setLabelFor(amount);
        top.add(label, BorderLayout.NORTH);

        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        amount.setColumns(12);
        amount.setHorizontalAlignment(JTextField.RIGHT);
        amount.setPreferredSize(new Dimension(200, depositButton.getPreferredSize().height));
        // Primary button: the accent fill a default button would get, without becoming the window's default
        // (which would make Enter deposit from every tab).
        depositButton.putClientProperty("FlatLaf.style", "background: " + hex(Theme.ACCENT)
                + "; foreground: " + hex(Theme.TEXT) + "; borderColor: " + hex(Theme.ACCENT));
        row.add(amount);
        row.add(Box.createHorizontalStrut(Theme.GAP));
        row.add(depositButton);
        row.add(Box.createHorizontalStrut(Theme.GAP / 2));
        row.add(withdrawButton);
        row.add(Box.createHorizontalStrut(Theme.GAP * 3 / 2));
        message.setForeground(Theme.MUTED);
        row.add(message);
        top.add(row, BorderLayout.CENTER);

        JLabel heading = new JLabel("History");
        heading.setForeground(Theme.MUTED);
        heading.setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, 0, 0));
        top.add(heading, BorderLayout.SOUTH);
        return top;
    }

    private JScrollPane buildTable() {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);
        TableColumnModel cols = table.getColumnModel();
        cols.getColumn(0).setPreferredWidth(160);
        cols.getColumn(1).setPreferredWidth(140);
        cols.getColumn(2).setCellRenderer(new SignedAmountRenderer());
        cols.getColumn(3).setCellRenderer(Renderers.money());
        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(Theme.line(1, 1, 1, 1));
        return scroll;
    }

    private void submit(TransferType type) {
        if (busy) {
            return;
        }
        message.setText(" ");
        BigDecimal value;
        try {
            value = InputParser.parseAmount(amount.getText());
        } catch (RuntimeException e) {
            Errors.show(this, e, message);
            return;
        }
        User user = ctx.currentUser();
        if (user == null) {
            return;
        }
        setBusy(true);
        new SwingWorker<FundTransfer, Void>() {
            @Override
            protected FundTransfer doInBackground() {
                return type == TransferType.DEPOSIT
                        ? ctx.fundsService.deposit(user.id(), value)
                        : ctx.fundsService.withdraw(user.id(), value);
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }
                setBusy(false);
                amount.requestFocusInWindow();
                try {
                    FundTransfer t = get();
                    message.setForeground(Theme.MUTED);
                    message.setText(successText(type, t.amount()));
                    amount.setText("");
                    frame.refreshBalance(); // also updates the Market hint and the Holdings cash figure
                    reload();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(FundsPanel.this, e, message);
                }
            }
        }.execute();
    }

    private void setBusy(boolean b) {
        busy = b;
        depositButton.setEnabled(!b);
        withdrawButton.setEnabled(!b);
        amount.setEnabled(!b);
    }

    private static String hex(Color c) {
        return String.format("#%06X", c.getRGB() & 0xFFFFFF);
    }

    /**
     * Signed money (+$360.00 / -$717.08), right-aligned, in plain TEXT: a buy is cash spent, not a loss, so the
     * GAIN/LOSS colours stay reserved for P&L.
     */
    static final class SignedAmountRenderer extends DefaultTableCellRenderer {
        SignedAmountRenderer() {
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                boolean hasFocus, int row, int column) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setText(value instanceof BigDecimal v ? Renderers.signedMoney(v) : "");
            return this;
        }
    }

    /** Read-only balance changes, newest first. */
    static final class HistoryTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"Date", "Type", "Amount", "Balance after"};
        private final List<BalanceChange> rows = new ArrayList<>();

        void setRows(List<BalanceChange> changes) {
            rows.clear();
            rows.addAll(changes);
            fireTableDataChanged();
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
            BalanceChange c = rows.get(row);
            return switch (column) {
                case 0 -> dateText(c.at());
                case 1 -> c.description();
                case 2 -> c.amount();
                default -> c.balanceAfter();
            };
        }
    }
}
