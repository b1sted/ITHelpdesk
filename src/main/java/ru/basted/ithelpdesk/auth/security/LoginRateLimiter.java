package ru.basted.ithelpdesk.auth.security;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ограничитель попыток входа.
 *
 * <p>Попытки считаются по паре «электронная почта + адрес клиента», поэтому
 * подбор пароля к чужой учётной записи с одного адреса блокирует только этого
 * клиента и не мешает владельцу войти из другого места. Дополнительно ведётся
 * счётчик по адресу клиента, чтобы перебор разных учётных записей с одного
 * адреса тоже упирался в лимит.
 *
 * <p>Состояние хранится в памяти процесса, поэтому лимит действует в пределах
 * одного экземпляра приложения.
 */
@Component
public class LoginRateLimiter {
    private final int maxAttempts;
    private final int maxAttemptsPerIp;
    private final long windowSeconds;
    private final int maxKeys;

    private final Map<String, AttemptWindow> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${app.rate-limit.max-attempts:5}") int maxAttempts,
            @Value("${app.rate-limit.max-attempts-per-ip:20}") int maxAttemptsPerIp,
            @Value("${app.rate-limit.window-seconds:300}") long windowSeconds,
            @Value("${app.rate-limit.max-keys:10000}") int maxKeys
    ) {
        this.maxAttempts = maxAttempts;
        this.maxAttemptsPerIp = maxAttemptsPerIp;
        this.windowSeconds = windowSeconds;
        this.maxKeys = maxKeys;
    }

    public void checkLogin(String email, String clientIp) {
        check(keyForAccount(email, clientIp), maxAttempts);
        check(keyForIp(clientIp), maxAttemptsPerIp);
    }

    public void resetLogin(String email, String clientIp) {
        attempts.remove(keyForAccount(email, clientIp));
        attempts.remove(keyForIp(clientIp));
    }

    void check(String key, int limit) {
        long now = Instant.now().getEpochSecond();
        evictIfNeeded(now);

        AttemptWindow window = attempts.compute(key, (ignored, existing) ->
                existing == null || isExpired(existing, now)
                        ? new AttemptWindow(now, new AtomicInteger())
                        : existing
        );

        if (window.count().incrementAndGet() > limit) {
            throw new RateLimitExceededException(
                    "Слишком много попыток входа. Попробуйте позже."
            );
        }
    }

    @Scheduled(fixedDelayString = "${app.rate-limit.cleanup-ms:60000}")
    public void cleanupExpired() {
        cleanupExpired(Instant.now().getEpochSecond());
    }

    void cleanupExpired(long nowEpochSecond) {
        attempts.entrySet().removeIf(entry -> isExpired(entry.getValue(), nowEpochSecond));
    }

    int trackedKeys() {
        return attempts.size();
    }

    static String keyForAccount(String email, String clientIp) {
        return "login:account:" + email + ":ip:" + clientIp;
    }

    static String keyForIp(String clientIp) {
        return "login:ip:" + clientIp;
    }

    private void evictIfNeeded(long nowEpochSecond) {
        if (attempts.size() < maxKeys) {
            return;
        }

        cleanupExpired(nowEpochSecond);
        while (attempts.size() >= maxKeys) {
            String victim = attempts.keySet().stream().findFirst().orElse(null);
            if (victim == null) {
                return;
            }
            attempts.remove(victim);
        }
    }

    private boolean isExpired(AttemptWindow window, long nowEpochSecond) {
        return nowEpochSecond - window.start() > windowSeconds;
    }

    private record AttemptWindow(long start, AtomicInteger count) {
    }
}
