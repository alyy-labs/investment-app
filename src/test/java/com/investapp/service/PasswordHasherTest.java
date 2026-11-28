package com.investapp.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PasswordHasherTest {
    @Test
    void sameInputsGiveSameHash() {
        String salt = PasswordHasher.newSalt();
        assertEquals(PasswordHasher.hash("secret1".toCharArray(), salt),
                PasswordHasher.hash("secret1".toCharArray(), salt));
    }

    @Test
    void differentSaltGivesDifferentHash() {
        assertNotEquals(PasswordHasher.hash("secret1".toCharArray(), PasswordHasher.newSalt()),
                PasswordHasher.hash("secret1".toCharArray(), PasswordHasher.newSalt()));
    }

    @Test
    void verifyChecksPassword() {
        String salt = PasswordHasher.newSalt();
        String h = PasswordHasher.hash("secret1".toCharArray(), salt);
        assertTrue(PasswordHasher.verify("secret1".toCharArray(), salt, h));
        assertFalse(PasswordHasher.verify("secret2".toCharArray(), salt, h));
    }
}
