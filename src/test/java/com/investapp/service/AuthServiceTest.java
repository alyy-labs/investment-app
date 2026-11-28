package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import com.investapp.fakes.InMemoryStore;
import com.investapp.model.User;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthServiceTest {
    private AuthService auth;

    @BeforeEach
    void setUp() {
        auth = new AuthService(new InMemoryStore());
    }

    private String msg(Runnable r) {
        return assertThrows(ValidationException.class, r::run).getMessage();
    }

    @Test
    void registerSucceedsWithZeroBalance() {
        User u = auth.register("ali", "Ali Khan", "abcdef".toCharArray());
        assertEquals("ali", u.username());
        assertEquals(new BigDecimal("0.00"), u.balance());
    }

    @Test
    void shortUsernameRejected() {
        assertEquals("Username must be 3\u201350 characters",
                msg(() -> auth.register("ab", "A", "abcdef".toCharArray())));
    }

    @Test
    void shortPasswordRejected() {
        assertEquals("Password must be at least 6 characters",
                msg(() -> auth.register("ali", "A", "abcde".toCharArray())));
    }

    @Test
    void duplicateUsernameRejected() {
        auth.register("ali", "A", "abcdef".toCharArray());
        assertEquals("Username already taken",
                msg(() -> auth.register("ali", "B", "abcdef".toCharArray())));
    }

    @Test
    void loginSucceeds() {
        User u = auth.register("ali", "A", "abcdef".toCharArray());
        assertEquals(u.id(), auth.login("ali", "abcdef".toCharArray()).id());
    }

    @Test
    void loginFailuresShareMessage() {
        auth.register("ali", "A", "abcdef".toCharArray());
        assertEquals("Invalid username or password", msg(() -> auth.login("ali", "wrong!!".toCharArray())));
        assertEquals("Invalid username or password", msg(() -> auth.login("nobody", "abcdef".toCharArray())));
    }

    @Test
    void usernamesTrimmedAndCaseSensitive() {
        auth.register("  ali  ", "A", "abcdef".toCharArray());
        assertEquals("ali", auth.login(" ali ", "abcdef".toCharArray()).username());
        assertEquals("Invalid username or password", msg(() -> auth.login("ALI", "abcdef".toCharArray())));
        assertDoesNotThrow(() -> auth.register("ALI", "B", "abcdef".toCharArray()));
    }
}
