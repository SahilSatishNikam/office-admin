package com.company.office_admin.security;

import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute-force protection tracking failed authentication attempts per key (username / IP).
 */
@Service
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    private static class AttemptRecord {
        int attempts;
        LocalDateTime lockedUntil;
    }

    private final Map<String, AttemptRecord> cache = new ConcurrentHashMap<>();

    public void loginSucceeded(String key) {
        if (key != null) {
            cache.remove(key.toLowerCase().trim());
        }
    }

    public void loginFailed(String key) {
        if (key == null || key.isBlank()) return;
        String norm = key.toLowerCase().trim();
        AttemptRecord rec = cache.computeIfAbsent(norm, k -> new AttemptRecord());
        synchronized (rec) {
            if (rec.lockedUntil != null && LocalDateTime.now().isAfter(rec.lockedUntil)) {
                rec.attempts = 0;
                rec.lockedUntil = null;
            }
            rec.attempts++;
            if (rec.attempts >= MAX_ATTEMPTS) {
                rec.lockedUntil = LocalDateTime.now().plusMinutes(LOCK_MINUTES);
            }
        }
    }

    public boolean isBlocked(String key) {
        if (key == null || key.isBlank()) return false;
        AttemptRecord rec = cache.get(key.toLowerCase().trim());
        if (rec == null) return false;
        synchronized (rec) {
            if (rec.lockedUntil == null) return false;
            if (LocalDateTime.now().isAfter(rec.lockedUntil)) {
                rec.attempts = 0;
                rec.lockedUntil = null;
                return false;
            }
            return true;
        }
    }
}
