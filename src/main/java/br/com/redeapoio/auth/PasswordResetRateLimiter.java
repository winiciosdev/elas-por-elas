package br.com.redeapoio.auth;

import br.com.redeapoio.common.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PasswordResetRateLimiter {
    private final int maxAttempts;
    private final Duration window;
    private final Map<String, Deque<Instant>> attemptsByKey = new ConcurrentHashMap<>();

    public PasswordResetRateLimiter(
        @Value("${app.password-reset.rate-limit-max:5}") int maxAttempts,
        @Value("${app.password-reset.rate-limit-window-minutes:15}") long windowMinutes
    ) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.window = Duration.ofMinutes(Math.max(1, windowMinutes));
    }

    public void checkAndRecord(String clientIp, String normalizedEmail) {
        Instant now = Instant.now();
        String ipKey = "ip:" + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim());
        String emailKey = "email:" + normalizedEmail;

        recordAndVerify(ipKey, now);
        recordAndVerify(emailKey, now);
    }

    private void recordAndVerify(String key, Instant now) {
        Deque<Instant> timestamps = attemptsByKey.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            Instant cutoff = now.minus(window);
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxAttempts) {
                throw new RateLimitExceededException(
                    "Muitas tentativas de recuperação de senha. Aguarde alguns minutos antes de tentar novamente."
                );
            }
            timestamps.addLast(now);
        }
    }

    public void clear() {
        attemptsByKey.clear();
    }
}
