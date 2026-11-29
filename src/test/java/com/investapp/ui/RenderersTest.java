package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.math.BigDecimal;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.TableCellRenderer;
import org.junit.jupiter.api.Test;

class RenderersTest {
    private final JTable table = new JTable(1, 1);

    private JLabel render(TableCellRenderer r, Object value) {
        return (JLabel) r.getTableCellRendererComponent(table, value, false, false, 0, 0);
    }

    @Test
    void moneyIsRightAlignedCurrency() {
        JLabel l = render(Renderers.money(), new BigDecimal("1234.5"));
        assertEquals("$1,234.50", l.getText());
        assertEquals(SwingConstants.RIGHT, l.getHorizontalAlignment());
    }

    @Test
    void pnlHasSignAndColour() {
        TableCellRenderer r = Renderers.pnl();
        JLabel gain = render(r, new BigDecimal("12.3"));
        assertEquals("+$12.30", gain.getText());
        assertEquals(Theme.GAIN, gain.getForeground());

        JLabel loss = render(r, new BigDecimal("-5"));
        assertEquals("-$5.00", loss.getText());
        assertEquals(Theme.LOSS, loss.getForeground());

        JLabel zero = render(r, BigDecimal.ZERO);
        assertEquals("$0.00", zero.getText());
        assertNotEquals(Theme.GAIN, zero.getForeground());
        assertNotEquals(Theme.LOSS, zero.getForeground());
        assertEquals(SwingConstants.RIGHT, zero.getHorizontalAlignment());
    }

    @Test
    void priceShowsSubDollarDecimalsRightAligned() {
        JLabel l = render(Renderers.price(), new BigDecimal("0.0612345"));
        assertEquals("$0.0612345", l.getText());
        assertEquals(SwingConstants.RIGHT, l.getHorizontalAlignment());
        assertEquals("$1,234.50", render(Renderers.price(), new BigDecimal("1234.5")).getText());
        assertEquals("", render(Renderers.price(), null).getText());
    }

    @Test
    void pnlPriceColoursSubCentChanges() {
        TableCellRenderer r = Renderers.pnlPrice();
        JLabel loss = render(r, new BigDecimal("-0.0012"));
        assertEquals("-$0.0012", loss.getText());
        assertEquals(Theme.LOSS, loss.getForeground());

        JLabel gain = render(r, new BigDecimal("19.07"));
        assertEquals("+$19.07", gain.getText());
        assertEquals(Theme.GAIN, gain.getForeground());

        JLabel zero = render(r, BigDecimal.ZERO);
        assertEquals("$0.00", zero.getText());
        assertNotEquals(Theme.GAIN, zero.getForeground());
        assertNotEquals(Theme.LOSS, zero.getForeground());
    }

    @Test
    void pnlPercentHasSign() {
        assertEquals("-0.50%", render(Renderers.pnlPercent(), new BigDecimal("-0.5")).getText());
    }

    @Test
    void quantityDropsTrailingZeros() {
        JLabel l = render(Renderers.quantity(), new BigDecimal("0.50000000"));
        assertEquals("0.5", l.getText());
        assertEquals(SwingConstants.RIGHT, l.getHorizontalAlignment());
        assertEquals("", render(Renderers.quantity(), null).getText());
    }
}
