package com.investapp.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One change to a user's cash balance: a deposit, a withdrawal, a buy or a sell. {@code amount} is signed (+ for
 * deposits and sells, - for withdrawals and buys); {@code description} reads e.g. "Deposit" or "Buy 2 AAPL".
 */
public record BalanceChange(LocalDateTime at, String description, BigDecimal amount, BigDecimal balanceAfter) {}
