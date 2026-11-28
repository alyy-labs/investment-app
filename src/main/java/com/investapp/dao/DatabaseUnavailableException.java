package com.investapp.dao;

/** Unchecked exception raised when the database cannot be reached; the message is safe to show to the user. */
public class DatabaseUnavailableException extends RuntimeException {
    public DatabaseUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
