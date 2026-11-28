package com.investapp.dao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DatabaseTest {
    @Test
    void badUrlGivesFriendlyMessage() {
        Database db = new Database("jdbc:mysql://localhost:1/none", "root", "");
        DatabaseUnavailableException e = assertThrows(DatabaseUnavailableException.class, db::connect);
        assertEquals("Cannot connect to the database. Check that MySQL is running and config.properties is correct.",
                e.getMessage());
    }
}
