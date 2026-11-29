package com.investapp.ui;

import com.investapp.model.AssetCategory;
import com.investapp.model.Holding;
import com.investapp.model.Quote;
import com.investapp.model.Trade;
import com.investapp.model.TradeSide;
import com.investapp.model.User;
import com.investapp.service.PriceListener;
import com.investapp.service.TradingService;
import com.investapp.util.InputParser;
import com.investapp.util.Money;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Modal dialog for one asset: its price, how much the user owns, and Buy / Sell for a typed quantity. */
public class AssetDialog extends JDialog implements PriceListener {
    private final AppContext ctx;
    private final MainFrame frame;
    private Quote quote;
    private boolean busy;

    private final JLabel price = new JLabel();
    private final JLabel change = new JLabel();
    private final JLabel owned = new JLabel("Owned: …");
    private final JTextField quantity = new JTextField();
    private final JLabel estimate = new JLabel(" ");
    private final JLabel message = new JLabel(" ");
    private final JButton buyButton = new JButton("Buy");
    private final JButton sellButton = new JButton("Sell");
    private final JButton closeButton = new JButton("Close");

    public AssetDialog(AppContext ctx, MainFrame frame, Quote quote) {
        super(frame, quote.asset().name(), ModalityType.APPLICATION_MODAL);
        this.ctx = ctx;
        this.frame = frame;
        this.quote = quote;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setResizable(false);

        price.setName("price");
        change.setName("change");
        owned.setName("owned");
        quantity.setName("quantity");
        estimate.setName("estimate");
        message.setName("message");
        buyButton.setName("buy");
        sellButton.setName("sell");
        closeButton.setName("close");

        setContentPane(buildContent());
        getRootPane().setDefaultButton(buyButton);
        buyButton.addActionListener(e -> submit(TradeSide.BUY));
        sellButton.addActionListener(e -> submit(TradeSide.SELL));
        closeButton.addActionListener(e -> dispose());
        quantity.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                typed();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                typed();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                typed();
            }
        });

        showQuote();
        ctx.marketService.addListener(this);
        loadOwned();
        pack();
        setLocationRelativeTo(frame);
    }

    @Override
    public void dispose() {
        ctx.marketService.removeListener(this);
        super.dispose();
    }

    /** Keeps the shown price current while the dialog is open. Called on a background thread. */
    @Override
    public void pricesUpdated(AssetCategory category, List<Quote> quotes) {
        String symbol = quote.asset().symbol();
        for (Quote q : quotes) {
            if (q.asset().symbol().equals(symbol)) {
                SwingUtilities.invokeLater(() -> {
                    if (isDisplayable()) {
                        quote = q;
                        showQuote();
                    }
                });
            }
        }
    }

    static String confirmText(TradeSide side, BigDecimal qty, String symbol, BigDecimal unitPrice) {
        String verb = side == TradeSide.BUY ? "Buy" : "Sell";
        return verb + " " + plain(qty) + " " + symbol + " at " + Money.formatPrice(unitPrice) + " for "
                + Money.format(TradingService.totalFor(qty, unitPrice)) + "?";
    }

    static String successText(TradeSide side, BigDecimal qty, String symbol) {
        return (side == TradeSide.BUY ? "Bought " : "Sold ") + plain(qty) + " " + symbol;
    }

    /** "Estimated total: $x" for valid input, blank otherwise. */
    static String estimateText(String input, BigDecimal unitPrice) {
        try {
            BigDecimal qty = InputParser.parseQuantity(input);
            return "Estimated total: " + Money.format(TradingService.totalFor(qty, unitPrice));
        } catch (RuntimeException e) {
            return " ";
        }
    }

    private static String plain(BigDecimal qty) {
        BigDecimal q = qty.stripTrailingZeros();
        return (q.scale() < 0 ? q.setScale(0) : q).toPlainString();
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(Theme.GAP * 2, Theme.GAP * 2, Theme.GAP * 2, Theme.GAP * 2));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;
        c.weightx = 1;

        JLabel name = Theme.style(new JLabel(quote.asset().name()), "h3");
        JLabel meta = new JLabel(quote.asset().symbol() + " · " + quote.asset().category().displayName());
        meta.setForeground(Theme.MUTED);
        c.insets = new Insets(0, 0, Theme.GAP / 3, 0);
        form.add(name, c);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP * 3 / 2, 0);
        form.add(meta, c);

        Theme.style(price, "h1");
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP / 3, 0);
        form.add(price, c);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(change, c);

        owned.setForeground(Theme.MUTED);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP * 3 / 2, 0);
        form.add(owned, c);

        LoginFrame.addField(form, c, "Quantity", quantity);
        c.insets = new Insets(0, 0, Theme.GAP / 3, 0);
        estimate.setForeground(Theme.MUTED);
        c.gridy++;
        form.add(estimate, c);
        message.setForeground(Theme.LOSS);
        c.gridy++;
        c.insets = new Insets(0, 0, Theme.GAP, 0);
        form.add(message, c);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.add(buyButton);
        buttons.add(Box.createHorizontalStrut(Theme.GAP / 2));
        buttons.add(sellButton);
        buttons.add(Box.createHorizontalStrut(Theme.GAP * 2));
        buttons.add(closeButton);
        c.gridy++;
        c.insets = new Insets(0, 0, 0, 0);
        form.add(buttons, c);
        return form;
    }

    private void showQuote() {
        price.setText(Money.formatPrice(quote.price()));
        BigDecimal ch = quote.change();
        BigDecimal pct = quote.changePercent();
        if (ch == null || pct == null) {
            change.setText(" ");
        } else {
            change.setText(Money.signedPrice(ch) + "  (" + Money.percent(pct) + ")");
            int sign = Money.roundPrice(ch).signum();
            change.setForeground(sign > 0 ? Theme.GAIN : sign < 0 ? Theme.LOSS : Theme.MUTED);
        }
        inputChanged();
    }

    /** A new quantity makes the last error stale. */
    private void typed() {
        message.setText(" ");
        inputChanged();
    }

    private void inputChanged() {
        estimate.setText(estimateText(quantity.getText(), quote.price()));
    }

    private void loadOwned() {
        User user = ctx.currentUser();
        if (user == null) {
            return;
        }
        String symbol = quote.asset().symbol();
        new SwingWorker<BigDecimal, Void>() {
            @Override
            protected BigDecimal doInBackground() {
                for (Holding h : ctx.portfolioService.summarize(user.id()).holdings()) {
                    if (h.symbol().equals(symbol)) {
                        return h.quantity();
                    }
                }
                return BigDecimal.ZERO;
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }
                try {
                    owned.setText("Owned: " + plain(get()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    owned.setText("Owned: unavailable");
                }
            }
        }.execute();
    }

    private void submit(TradeSide side) {
        if (busy) {
            return;
        }
        message.setText(" ");
        BigDecimal qty;
        try {
            qty = InputParser.parseQuantity(quantity.getText());
        } catch (RuntimeException e) {
            Errors.show(this, e, message);
            return;
        }
        User user = ctx.currentUser();
        if (user == null) {
            return;
        }
        setBusy(true);
        new SwingWorker<Quote, Void>() {
            @Override
            protected Quote doInBackground() {
                return ctx.marketService.freshQuote(quote.asset());
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }
                boolean handedOff = false;
                try {
                    Quote fresh = get();
                    quote = fresh;
                    showQuote();
                    int answer = JOptionPane.showConfirmDialog(AssetDialog.this,
                            confirmText(side, qty, fresh.asset().symbol(), fresh.price()),
                            side == TradeSide.BUY ? "Confirm purchase" : "Confirm sale",
                            JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                    if (answer == JOptionPane.YES_OPTION) {
                        trade(side, user.id(), qty, fresh);
                        handedOff = true;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(AssetDialog.this, e, message);
                } finally {
                    if (!handedOff) {
                        setBusy(false);
                    }
                }
            }
        }.execute();
    }

    private void trade(TradeSide side, long userId, BigDecimal qty, Quote at) {
        new SwingWorker<Trade, Void>() {
            @Override
            protected Trade doInBackground() {
                return side == TradeSide.BUY
                        ? ctx.tradingService.buy(userId, at.asset(), qty, at)
                        : ctx.tradingService.sell(userId, at.asset(), qty, at);
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return;
                }
                boolean succeeded = false;
                try {
                    Trade t = get();
                    succeeded = true;
                    frame.tradeCompleted();
                    JOptionPane.showMessageDialog(AssetDialog.this, successText(side, t.quantity(), t.symbol()),
                            side == TradeSide.BUY ? "Purchase complete" : "Sale complete",
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(AssetDialog.this, e, message);
                } finally {
                    setBusy(false);
                }
                if (succeeded) {
                    dispose();
                }
            }
        }.execute();
    }

    private void setBusy(boolean b) {
        busy = b;
        buyButton.setEnabled(!b);
        sellButton.setEnabled(!b);
        quantity.setEnabled(!b);
    }
}
