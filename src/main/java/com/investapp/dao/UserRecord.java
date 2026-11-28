package com.investapp.dao;

import com.investapp.model.User;

public record UserRecord(User user, String passwordHash, String passwordSalt) {}
