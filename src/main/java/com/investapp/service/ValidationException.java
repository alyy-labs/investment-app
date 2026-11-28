package com.investapp.service;

/** Unchecked exception whose message is safe to show directly to the user. */
public class ValidationException extends RuntimeException {
    public ValidationException(String userMessage) {
        super(userMessage);
    }
}
