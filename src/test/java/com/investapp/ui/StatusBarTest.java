package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class StatusBarTest {
    @Test
    void liveTextUsesHoursAndMinutesInLocalZone() {
        Instant t = Instant.parse("2026-11-29T09:32:45Z");
        assertEquals("Live prices · updated 14:32", StatusBar.liveText(t, ZoneId.of("Asia/Karachi")));
    }

    @Test
    void snapshotTextShowsDate() {
        assertEquals("Offline data (snapshot from 2026-11-28)", StatusBar.snapshotText(LocalDate.of(2026, 11, 28)));
    }
}
