package com.investapp.service;

import com.investapp.dao.UserDao;
import com.investapp.dao.UserRecord;
import com.investapp.model.User;

public class AuthService {
    private static final String BAD_LOGIN = "Invalid username or password";
    private final UserDao users;

    public AuthService(UserDao users) {
        this.users = users;
    }

    public User register(String username, String fullName, char[] password) {
        String name = username == null ? "" : username.trim();
        if (name.length() < 3 || name.length() > 50) {
            throw new ValidationException("Username must be 3–50 characters");
        }
        if (password == null || password.length < 6) {
            throw new ValidationException("Password must be at least 6 characters");
        }
        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash(password, salt);
        String full = fullName == null ? "" : fullName.trim();
        return users.insert(name, full, hash, salt);
    }

    public User login(String username, char[] password) {
        String name = username == null ? "" : username.trim();
        UserRecord rec = users.findByUsername(name).orElseThrow(() -> new ValidationException(BAD_LOGIN));
        if (password == null || !PasswordHasher.verify(password, rec.passwordSalt(), rec.passwordHash())) {
            throw new ValidationException(BAD_LOGIN);
        }
        return rec.user();
    }
}
