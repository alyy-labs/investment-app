package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class NewsPanelTest {
    @Test
    void metaLineShowsSourceAndLocalTime() {
        Instant at = Instant.parse("2026-11-29T09:05:42Z");
        assertEquals("Reuters · 2026-11-29 09:05", NewsPanel.metaText("Reuters", at, ZoneOffset.UTC));
        assertEquals("Reuters · 2026-11-29 14:05", NewsPanel.metaText("Reuters", at, ZoneId.of("Asia/Karachi")));
        assertEquals("2026-11-29 09:05", NewsPanel.metaText("  ", at, ZoneOffset.UTC));
        assertEquals("Reuters", NewsPanel.metaText("Reuters", null, ZoneOffset.UTC));
    }

    @Test
    void shortSummaryIsKeptAsIs() {
        assertEquals("Stocks rose on Friday.", NewsPanel.summaryText("Markets", "  Stocks rose\non Friday. "));
        assertEquals("", NewsPanel.summaryText("Markets", null));
    }

    @Test
    void longSummaryIsCutAtAWordWithEllipsis() {
        String word = "market ";
        String longText = word.repeat(60); // 420 characters
        String cut = NewsPanel.summaryText("Markets", longText);
        assertTrue(cut.endsWith("market…"), cut);
        assertTrue(cut.length() <= NewsPanel.SUMMARY_CHARS + 1, "length " + cut.length());
        assertTrue(cut.length() > NewsPanel.SUMMARY_CHARS - word.length(), "length " + cut.length());
    }

    @Test
    void summaryWithoutSpacesIsCutHard() {
        String cut = NewsPanel.summaryText("Markets", "x".repeat(400));
        assertEquals(NewsPanel.SUMMARY_CHARS + 1, cut.length());
        assertTrue(cut.endsWith("…"));
    }

    @Test
    void summaryThatRepeatsTheHeadlineIsHidden() {
        assertEquals("", NewsPanel.summaryText("Banco Master CEO arrested, sources say - Reuters",
                "Banco Master CEO arrested, sources say  Reuters"));
        assertEquals("Shares fell 3%.", NewsPanel.summaryText("Banco Master CEO arrested", "Shares fell 3%."));
    }

    @Test
    void onlyAbsoluteWebLinksAreOpened() {
        assertTrue(NewsPanel.uriOf("https://www.reuters.com/markets/x").isPresent());
        assertTrue(NewsPanel.uriOf("http://example.com").isPresent());
        assertTrue(NewsPanel.uriOf(null).isEmpty());
        assertTrue(NewsPanel.uriOf("").isEmpty());
        assertTrue(NewsPanel.uriOf("not a url").isEmpty());
        assertTrue(NewsPanel.uriOf("/relative/path").isEmpty());
        assertTrue(NewsPanel.uriOf("file:///C:/Windows/system.ini").isEmpty());
        assertTrue(NewsPanel.uriOf("javascript:alert(1)").isEmpty());
    }
}
