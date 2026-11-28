package com.investapp.ui;

import com.investapp.util.Money;
import java.awt.Component;
import java.math.BigDecimal;
import java.util.function.Function;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;

/** Right-aligned cell renderers for numeric table columns. Cells hold BigDecimal values (null shows blank). */
public final class Renderers {
    private Renderers() {}

    /** $1,234.56 / -$5.00. */
    public static TableCellRenderer money() {
        return new NumberRenderer(Money::format, false);
    }

    /** +$12.30 in GAIN, -$5.00 in LOSS, $0.00 uncoloured. For P&L amounts only. */
    public static TableCellRenderer pnl() {
        return new NumberRenderer(Renderers::signedMoney, true);
    }

    /** +0.81% in GAIN, -0.50% in LOSS. For P&L percentages only. */
    public static TableCellRenderer pnlPercent() {
        return new NumberRenderer(Money::percent, true);
    }

    /** Quantity without trailing zeros, e.g. 0.5 or 12. */
    public static TableCellRenderer quantity() {
        return new NumberRenderer(v -> v.stripTrailingZeros().toPlainString(), false);
    }

    static String signedMoney(BigDecimal v) {
        BigDecimal c = Money.cents(v);
        return c.signum() > 0 ? "+" + Money.format(c) : Money.format(c);
    }

    private static final class NumberRenderer extends DefaultTableCellRenderer {
        private final Function<BigDecimal, String> format;
        private final boolean colourBySign;

        NumberRenderer(Function<BigDecimal, String> format, boolean colourBySign) {
            this.format = format;
            this.colourBySign = colourBySign;
            setHorizontalAlignment(SwingConstants.RIGHT);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                boolean hasFocus, int row, int column) {
            // DefaultTableCellRenderer remembers any colour set on it; clear the last cell's GAIN/LOSS first.
            setForeground(null);
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!(value instanceof BigDecimal v)) {
                setText(value == null ? "" : value.toString());
                return this;
            }
            setText(format.apply(v));
            if (colourBySign) {
                int sign = Money.cents(v).signum();
                if (sign > 0) {
                    setForeground(Theme.GAIN);
                } else if (sign < 0) {
                    setForeground(Theme.LOSS);
                }
            }
            return this;
        }
    }
}
