package com.investapp.dao;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/** Opens JDBC connections to MySQL. */
public class Database {
    static final String UNAVAILABLE_MESSAGE =
            "Cannot connect to the database. Check that MySQL is running and config.properties is correct.";

    private final String url;
    private final String user;
    private final String password;

    public Database(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
    }

    public Connection connect() {
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            throw new DatabaseUnavailableException(UNAVAILABLE_MESSAGE, e);
        }
    }
}
