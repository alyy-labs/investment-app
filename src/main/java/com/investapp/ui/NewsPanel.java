package com.investapp.ui;

import com.investapp.model.NewsItem;
import com.investapp.model.PriceSource;
import com.investapp.service.NewsResult;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;

/** News tab: the latest market headlines, loaded the first time the tab is opened. Double-click opens the story. */
public class NewsPanel extends JPanel {
    static final int SUMMARY_CHARS = 180;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final AppContext ctx;
    private final MainFrame frame;
    private final DefaultListModel<NewsItem> model = new DefaultListModel<>();
    private final JList<NewsItem> list = new JList<>(model) {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true; // rows wrap to the window instead of scrolling sideways
        }
    };
    private final JLabel note = new JLabel(" ");
    private final JLabel loading = new JLabel("Loading…");
    private final JButton refresh = new JButton("Refresh");
    private boolean loaded;

    public NewsPanel(AppContext ctx, MainFrame frame) {
        super(new BorderLayout(0, Theme.GAP / 2));
        this.ctx = ctx;
        this.frame = frame;
        setName("news");
        setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, Theme.GAP, 0));
        list.setName("newsList");
        note.setName("newsNote");
        loading.setName("newsLoading");
        refresh.setName("newsRefresh");

        add(buildTop(), BorderLayout.NORTH);
        add(buildList(), BorderLayout.CENTER);
        refresh.addActionListener(e -> load());
    }

    /** Loads the headlines the first time the tab is shown; later loads come from Refresh. Call on the EDT. */
    public void loadOnce() {
        if (!loaded) {
            load();
        }
    }

    /** Fetches the headlines in the background. Call on the EDT. */
    public void load() {
        loaded = true;
        setLoading(true);
        new SwingWorker<NewsResult, Void>() {
            @Override
            protected NewsResult doInBackground() {
                return ctx.newsService.latest();
            }

            @Override
            protected void done() {
                if (!isDisplayable()) {
                    return; // logged out while loading
                }
                setLoading(false);
                try {
                    show(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e) {
                    Errors.show(NewsPanel.this, e, null);
                }
            }
        }.execute();
    }

    private void show(NewsResult result) {
        model.clear();
        model.addAll(result.items());
        if (!result.items().isEmpty()) {
            list.ensureIndexIsVisible(0);
        }
        if (result.source() == PriceSource.SNAPSHOT) {
            note.setText(StatusBar.snapshotText(ctx.marketService.snapshotTakenOn()));
            frame.showSnapshot(ctx.marketService.snapshotTakenOn());
        } else if (result.items().isEmpty()) {
            note.setText("No headlines right now.");
        } else {
            note.setText("Updated " + HH_MM.format(Instant.now().atZone(ZoneId.systemDefault()))
                    + " · double-click a headline to open it");
        }
    }

    private void setLoading(boolean b) {
        loading.setVisible(b);
        refresh.setEnabled(!b);
    }

    private JPanel buildTop() {
        JPanel top = new JPanel(new BorderLayout());
        note.setForeground(Theme.MUTED);
        top.add(note, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        loading.setForeground(Theme.MUTED);
        loading.setVisible(false);
        right.add(loading);
        right.add(Box.createHorizontalStrut(Theme.GAP));
        right.add(refresh);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private JScrollPane buildList() {
        list.setCellRenderer(new NewsRenderer());
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() != 2) {
                    return;
                }
                Point p = e.getPoint();
                int i = list.locationToIndex(p);
                Rectangle cell = i < 0 ? null : list.getCellBounds(i, i);
                // locationToIndex picks the last row for a click in the empty space below it
                if (cell != null && cell.contains(p)) {
                    open(model.get(i));
                }
            }
        });
        KeyStroke enter = KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0);
        list.getInputMap(JComponent.WHEN_FOCUSED).put(enter, "openStory");
        list.getActionMap().put("openStory", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                NewsItem item = list.getSelectedValue();
                if (item != null) {
                    open(item);
                }
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.setBorder(Theme.line(1, 1, 1, 1));
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    /** Opens the story in the default browser. A missing or invalid link, or no browser support, does nothing. */
    private void open(NewsItem item) {
        Optional<URI> uri = uriOf(item.url());
        if (uri.isEmpty() || !Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            return;
        }
        try {
            Desktop.getDesktop().browse(uri.get());
        } catch (IOException | RuntimeException e) {
            // no browser could be started: nothing useful to tell the user
        }
    }

    /** An absolute http(s) link, or empty for a null, blank, malformed or non-web URL. */
    static Optional<URI> uriOf(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme();
            if (scheme == null || uri.getHost() == null
                    || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
                return Optional.empty();
            }
            return Optional.of(uri);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** "Reuters · 2026-11-29 14:05" in the given zone; the source is left out when the feed has none. */
    static String metaText(String source, Instant publishedAt, ZoneId zone) {
        String time = publishedAt == null ? "" : TIME.format(publishedAt.atZone(zone));
        if (source == null || source.isBlank()) {
            return time;
        }
        return time.isEmpty() ? source.trim() : source.trim() + " · " + time;
    }

    /**
     * The summary on one line, cut at a word boundary near {@link #SUMMARY_CHARS} characters with "…". Empty when
     * there is none or it only repeats the headline (ignoring punctuation and case).
     */
    static String summaryText(String headline, String summary) {
        if (summary == null || letters(summary).equals(letters(headline))) {
            return "";
        }
        String s = summary.strip().replaceAll("\\s+", " ");
        if (s.length() <= SUMMARY_CHARS) {
            return s;
        }
        int cut = s.lastIndexOf(' ', SUMMARY_CHARS);
        if (cut < SUMMARY_CHARS / 2) {
            cut = SUMMARY_CHARS;
        }
        return s.substring(0, cut).stripTrailing().replaceAll("[\\s,;:.\\-]+$", "") + "…";
    }

    private static String letters(String s) {
        return s == null ? "" : s.replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT);
    }

    /**
     * One row: bold headline, muted "source · time", and up to two lines of summary, with a line underneath. A row
     * without a summary is shorter, so a feed that leaves summaries empty doesn't show gaps.
     */
    private static final class NewsRenderer extends JPanel implements ListCellRenderer<NewsItem> {
        private static final int PAD_V = Theme.GAP * 3 / 4;
        private static final int PAD_H = Theme.GAP;
        private static final int LINE_GAP = 3;
        private final JLabel headline = new JLabel();
        private final JLabel meta = new JLabel();
        private final JTextArea summary = new JTextArea();

        NewsRenderer() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createCompoundBorder(Theme.line(0, 0, 1, 0),
                    BorderFactory.createEmptyBorder(PAD_V, PAD_H, PAD_V, PAD_H)));
            headline.setFont(headline.getFont().deriveFont(Font.BOLD));
            headline.setForeground(Theme.TEXT);
            meta.setForeground(Theme.MUTED);
            meta.setBorder(BorderFactory.createEmptyBorder(LINE_GAP, 0, 0, 0));
            summary.setLineWrap(true);
            summary.setWrapStyleWord(true);
            summary.setEditable(false);
            summary.setOpaque(false);
            summary.setFont(meta.getFont());
            summary.setForeground(Theme.TEXT);
            summary.setBorder(BorderFactory.createEmptyBorder(LINE_GAP + 2, 0, 0, 0));
            // Two lines tall whatever the text; the width comes from the list, so the height never depends on it.
            int twoLines = LINE_GAP + 2 + 2 * summary.getFontMetrics(summary.getFont()).getHeight();
            summary.setPreferredSize(new Dimension(0, twoLines));
            summary.setMaximumSize(new Dimension(Integer.MAX_VALUE, twoLines));
            for (JComponent c : List.of(headline, meta, summary)) {
                c.setAlignmentX(Component.LEFT_ALIGNMENT);
            }
            add(headline);
            add(meta);
            add(summary);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends NewsItem> list, NewsItem item, int index,
                boolean isSelected, boolean cellHasFocus) {
            headline.setText(item.headline());
            meta.setText(metaText(item.source(), item.publishedAt(), ZoneId.systemDefault()));
            String text = summaryText(item.headline(), item.summary());
            summary.setText(text);
            summary.setVisible(!text.isEmpty());
            setOpaque(true);
            setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            return this;
        }
    }
}
