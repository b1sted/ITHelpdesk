package ru.basted.ithelpdesk.auth.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {
    @Test
    void removesExpiredAttemptWindows() {
        LoginRateLimiter limiter = new LoginRateLimiter(5, 20, 300, 1000);
        limiter.checkLogin("user@company.ru", "10.0.0.1");

        assertEquals(2, limiter.trackedKeys());

        limiter.cleanupExpired(Instant.now().getEpochSecond() + 301);

        assertEquals(0, limiter.trackedKeys());
    }

    @Test
    void keepsActiveAttemptWindows() {
        LoginRateLimiter limiter = new LoginRateLimiter(5, 20, 300, 1000);
        limiter.checkLogin("user@company.ru", "10.0.0.1");

        limiter.cleanupExpired(Instant.now().getEpochSecond());

        assertEquals(2, limiter.trackedKeys());
    }

    @Test
    void blocksAttemptsAboveConfiguredLimit() {
        LoginRateLimiter limiter = new LoginRateLimiter(2, 20, 300, 1000);

        limiter.checkLogin("user@company.ru", "10.0.0.1");
        limiter.checkLogin("user@company.ru", "10.0.0.1");

        assertThrows(
                RateLimitExceededException.class,
                () -> limiter.checkLogin("user@company.ru", "10.0.0.1")
        );
    }

    @Test
    void doesNotBlockAccountFromAnotherAddress() {
        LoginRateLimiter limiter = new LoginRateLimiter(2, 20, 300, 1000);

        limiter.checkLogin("victim@company.ru", "10.0.0.1");
        limiter.checkLogin("victim@company.ru", "10.0.0.1");
        assertThrows(
                RateLimitExceededException.class,
                () -> limiter.checkLogin("victim@company.ru", "10.0.0.1")
        );

        limiter.checkLogin("victim@company.ru", "10.0.0.2");
    }

    @Test
    void blocksAddressSprayingManyAccounts() {
        LoginRateLimiter limiter = new LoginRateLimiter(5, 3, 300, 1000);

        limiter.checkLogin("first@company.ru", "10.0.0.1");
        limiter.checkLogin("second@company.ru", "10.0.0.1");
        limiter.checkLogin("third@company.ru", "10.0.0.1");

        assertThrows(
                RateLimitExceededException.class,
                () -> limiter.checkLogin("fourth@company.ru", "10.0.0.1")
        );
        limiter.checkLogin("first@company.ru", "10.0.0.2");
    }

    @Test
    void keepsTrackedKeysWithinConfiguredBound() {
        LoginRateLimiter limiter = new LoginRateLimiter(5, 20, 300, 2);

        limiter.checkLogin("first@company.ru", "10.0.0.1");
        limiter.checkLogin("second@company.ru", "10.0.0.2");
        limiter.checkLogin("third@company.ru", "10.0.0.3");

        assertEquals(2, limiter.trackedKeys());
    }

    @Test
    void resetRemovesWindows() {
        LoginRateLimiter limiter = new LoginRateLimiter(5, 20, 300, 1000);
        limiter.checkLogin("user@company.ru", "10.0.0.1");

        limiter.resetLogin("user@company.ru", "10.0.0.1");

        assertEquals(0, limiter.trackedKeys());
    }
}
