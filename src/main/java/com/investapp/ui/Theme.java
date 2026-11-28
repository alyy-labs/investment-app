package com.investapp.ui;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import java.awt.Color;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.border.Border;

/** The app's look: FlatLaf Dark with the fixed palette, small corner radius and one base spacing unit. */
public final class Theme {
    public static final Color BG = new Color(0x141619);
    public static final Color PANEL = new Color(0x1C1F23);
    public static final Color ACCENT = new Color(0x4A7FB5);
    public static final Color TEXT = new Color(0xD6D8DB);
    public static final Color MUTED = new Color(0x8A9099);
    public static final Color GAIN = new Color(0x4CA36B);
    public static final Color LOSS = new Color(0xC9574C);

    /** Base spacing unit in pixels; larger gaps are multiples of it. */
    public static final int GAP = 12;

    private static final int ARC = 4;

    private Theme() {}

    public static void install() {
        // Lets FlatLaf derive hover, pressed and border shades from the palette instead of its own blue.
        FlatLaf.setGlobalExtraDefaults(Map.of(
                "@accentColor", hex(ACCENT),
                "@background", hex(BG),
                "@foreground", hex(TEXT)));
        FlatDarkLaf.setup();

        UIManager.put("Button.arc", ARC);
        UIManager.put("Component.arc", ARC);
        UIManager.put("TextComponent.arc", ARC);
        UIManager.put("CheckBox.arc", ARC);

        UIManager.put("Panel.background", BG);
        UIManager.put("RootPane.background", BG);
        UIManager.put("OptionPane.background", BG);
        UIManager.put("TabbedPane.background", BG);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.disabledForeground", MUTED);

        UIManager.put("TextField.background", PANEL);
        UIManager.put("PasswordField.background", PANEL);
        UIManager.put("FormattedTextField.background", PANEL);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("PasswordField.foreground", TEXT);

        UIManager.put("Table.background", PANEL);
        UIManager.put("Table.foreground", TEXT);
        UIManager.put("Table.rowHeight", 26);
        UIManager.put("Table.showHorizontalLines", true);
        UIManager.put("Table.showVerticalLines", false);
        UIManager.put("TableHeader.background", PANEL);
        UIManager.put("TableHeader.foreground", MUTED);
        UIManager.put("ScrollPane.background", PANEL);
        UIManager.put("Viewport.background", PANEL);
        UIManager.put("List.background", PANEL);

        UIManager.put("Component.accentColor", ACCENT);
        UIManager.put("Component.focusColor", ACCENT);
        UIManager.put("Component.focusedBorderColor", ACCENT);
        UIManager.put("Button.default.background", ACCENT);
        UIManager.put("Button.default.foreground", TEXT);
        UIManager.put("Button.default.focusedBackground", ACCENT);
        UIManager.put("Button.default.borderColor", ACCENT);
        UIManager.put("Button.default.focusedBorderColor", TEXT);

        UIManager.put("TabbedPane.underlineColor", ACCENT);
        UIManager.put("TabbedPane.inactiveUnderlineColor", ACCENT);
        UIManager.put("TabbedPane.selectedForeground", TEXT);
        UIManager.put("TabbedPane.foreground", MUTED);
        UIManager.put("TabbedPane.tabHeight", 34);
    }

    /** A 1px line in the theme's border colour along the given sides. */
    public static Border line(int top, int left, int bottom, int right) {
        Color c = UIManager.getColor("Component.borderColor");
        return BorderFactory.createMatteBorder(top, left, bottom, right, c == null ? MUTED.darker() : c);
    }

    /** Applies one of FlatLaf's type styles: "h2", "h3", "large", "small", etc. */
    public static <T extends JComponent> T style(T c, String styleClass) {
        c.putClientProperty("FlatLaf.styleClass", styleClass);
        return c;
    }

    private static String hex(Color c) {
        return String.format("#%06X", c.getRGB() & 0xFFFFFF);
    }
}
