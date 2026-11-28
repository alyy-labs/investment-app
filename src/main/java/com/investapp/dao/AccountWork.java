package com.investapp.dao;

@FunctionalInterface
public interface AccountWork<T> {
    T run(LockedAccount account);
}
