package com.investapp.dao;

public interface AccountStore {
    /** Runs work atomically against the user's locked account; any exception rolls everything back. */
    <T> T withLockedAccount(long userId, AccountWork<T> work);
}
