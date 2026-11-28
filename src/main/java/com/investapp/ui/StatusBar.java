package com.investapp.ui;

import java.awt.BorderLayout;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** One-line strip at the bottom of the main window that says where the prices come from. */
public class StatusBar extends JPanel {
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final JLabel label = new JLabel(" ");

    public StatusBar() {
        super(new BorderLayout());
        setBackground(Theme.PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                Theme.line(1, 0, 0, 0),
                BorderFactory.createEmptyBorder(Theme.GAP / 2, Theme.GAP, Theme.GAP / 2, Theme.GAP)));
        label.setForeground(Theme.MUTED);
        add(label, BorderLayout.WEST);
    }

    public void showLive(Instant updatedAt) {
        label.setText(liveText(updatedAt, ZoneId.systemDefault()));
    }

    public void showSnapshot(LocalDate takenOn) {
        label.setText(snapshotText(takenOn));
    }

    public String text() {
        return label.getText();
    }

    static String liveText(Instant updatedAt, ZoneId zone) {
        return "Live prices · updated " + HH_MM.format(updatedAt.atZone(zone));
    }

    static String snapshotText(LocalDate takenOn) {
        return "Offline data (snapshot from " + DAY.format(takenOn) + ")";
    }
}
