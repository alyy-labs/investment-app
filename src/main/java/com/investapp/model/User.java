package com.investapp.model;

import java.math.BigDecimal;

public record User(long id, String username, String fullName, BigDecimal balance) {}
