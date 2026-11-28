package com.investapp.dao;

import com.investapp.model.User;
import java.util.Optional;

public interface UserDao {
    Optional<UserRecord> findByUsername(String username);

    Optional<User> findById(long id);

    /** Inserts a user with balance 0.00; throws ValidationException("Username already taken") on duplicate. */
    User insert(String username, String fullName, String hash, String salt);
}
