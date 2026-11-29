package com.investapp.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.investapp.dao.UserDao;
import com.investapp.dao.UserRecord;
import com.investapp.model.User;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class AppContextTest {
    private static final User OLD = new User(7, "demo", "Demo", new BigDecimal("0.00"));
    private static final User FRESH = new User(7, "demo", "Demo", new BigDecimal("1000.00"));

    /** A UserDao whose findById runs {@code during} (standing in for the user acting mid-read), then returns FRESH. */
    private static AppContext context(Consumer<AppContext> during) {
        AppContext[] self = new AppContext[1];
        UserDao dao = new UserDao() {
            @Override
            public Optional<UserRecord> findByUsername(String username) {
                return Optional.empty();
            }

            @Override
            public Optional<User> findById(long id) {
                during.accept(self[0]);
                return Optional.of(FRESH);
            }

            @Override
            public User insert(String username, String fullName, String hash, String salt) {
                throw new UnsupportedOperationException();
            }
        };
        self[0] = new AppContext(null, null, null, null, null, null, dao);
        return self[0];
    }

    @Test
    void refreshStoresFreshUser() {
        AppContext ctx = context(c -> {});
        ctx.setCurrentUser(OLD);
        assertEquals(FRESH, ctx.refreshUser());
        assertEquals(FRESH, ctx.currentUser());
    }

    @Test
    void refreshFinishingAfterLogoutLeavesUserNull() {
        AppContext ctx = context(c -> c.setCurrentUser(null));
        ctx.setCurrentUser(OLD);
        assertEquals(FRESH, ctx.refreshUser());
        assertNull(ctx.currentUser());
    }

    @Test
    void refreshDoesNotOverwriteADifferentUserWhoLoggedIn() {
        User other = new User(9, "ali", "Ali", new BigDecimal("5.00"));
        AppContext ctx = context(c -> c.setCurrentUser(other));
        ctx.setCurrentUser(OLD);
        ctx.refreshUser();
        assertEquals(other, ctx.currentUser());
    }

    @Test
    void overlappingRefreshOfSameUserStillStores() {
        User newer = new User(7, "demo", "Demo", new BigDecimal("500.00"));
        AppContext ctx = context(c -> c.setCurrentUser(newer)); // another refresh landed first
        ctx.setCurrentUser(OLD);
        ctx.refreshUser();
        assertEquals(FRESH, ctx.currentUser());
    }
}
