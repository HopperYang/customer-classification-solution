package com.bank.rating.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DemoUserStoreTest {

    private final DemoUserStore store = new DemoUserStore();

    @Test
    void authenticatesDemoAccounts() {
        assertTrue(store.authenticate("admin", "admin123").isPresent());
        assertTrue(store.authenticate("maker", "maker123").isPresent());
        assertTrue(store.authenticate("checker", "checker123").isPresent());
        assertTrue(store.authenticate("admin", "wrong").isEmpty());
    }

    @Test
    void adminHasMakerAndCheckerAuthorities() {
        DemoUser admin = store.authenticate("admin", "admin123").orElseThrow();
        assertTrue(admin.authorities().contains(RatingAuthorities.MAKER));
        assertTrue(admin.authorities().contains(RatingAuthorities.CHECKER));
        assertTrue(admin.authorities().contains(RatingAuthorities.ADMIN));
    }
}
