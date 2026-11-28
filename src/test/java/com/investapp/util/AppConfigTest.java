package com.investapp.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppConfigTest {
    @Test
    void loadsValuesFromFile(@TempDir Path dir) throws IOException {
        Path f = dir.resolve("config.properties");
        Files.writeString(f, "db.url=jdbc:mysql://h/db\ndb.user=u\ndb.password=p\nfinnhub.key=k\n");
        AppConfig c = AppConfig.load(f);
        assertEquals("jdbc:mysql://h/db", c.dbUrl());
        assertEquals("u", c.dbUser());
        assertEquals("p", c.dbPassword());
        assertEquals("k", c.finnhubKey());
    }

    @Test
    void missingFileThrows(@TempDir Path dir) {
        assertThrows(IllegalStateException.class, () -> AppConfig.load(dir.resolve("nope.properties")));
    }
}
