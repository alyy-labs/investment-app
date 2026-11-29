package com.investapp.api;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.model.Asset;
import com.investapp.model.AssetCategory;
import com.investapp.model.Assets;
import com.investapp.model.PriceSource;
import com.investapp.model.Quote;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class SnapshotStoreTest {

    @Test
    void everyCatalogAssetHasSnapshotQuote() {
        SnapshotStore store = SnapshotStore.loadDefault();
        // The date moves whenever the snapshot is regenerated, so check consistency rather than a fixed day.
        Instant startOfDay = store.takenOn().atStartOfDay(ZoneOffset.UTC).toInstant();
        int count = 0;
        for (AssetCategory c : AssetCategory.values()) {
            for (Asset a : Assets.of(c)) {
                Quote q = store.quote(a).orElseThrow(() -> new AssertionError("missing " + a.symbol()));
                assertEquals(PriceSource.SNAPSHOT, q.source());
                assertTrue(q.price().signum() > 0);
                assertTrue(q.price().scale() <= 8);
                assertEquals(startOfDay, q.asOf());
                count++;
            }
        }
        assertEquals(40, count);
        assertFalse(store.takenOn().isBefore(LocalDate.of(2026, 11, 28)));
    }

    @Test
    void hasAtLeastTenNewsItems() {
        assertTrue(SnapshotStore.loadDefault().news().size() >= 10);
    }
}
