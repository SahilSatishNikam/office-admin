package com.company.office_admin.controller;

import com.company.office_admin.dto.AiGenerationResponse;
import com.company.office_admin.dto.AiPromptRequest;
import com.company.office_admin.service.AiCopilotService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@RestController
@RequestMapping("/api/ai")
public class AiCopilotApiController {

    private static final int MAX_REQUESTS_PER_MINUTE = 25;

    private static class WindowCounter {
        long windowEpochMinute;
        final AtomicInteger count = new AtomicInteger(0);
    }

    private final AiCopilotService aiCopilotService;
    private final Map<String, WindowCounter> rateLimits = new ConcurrentHashMap<>();

    public AiCopilotApiController(AiCopilotService aiCopilotService) {
        this.aiCopilotService = aiCopilotService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generateContent(@RequestBody AiPromptRequest request, Authentication auth) {
        if (isRateLimited(auth)) {
            return rateLimitResponse();
        }
        AiGenerationResponse response = aiCopilotService.generateCaptions(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/hashtags")
    public ResponseEntity<?> suggestHashtags(@RequestBody Map<String, String> payload, Authentication auth) {
        if (isRateLimited(auth)) {
            return rateLimitResponse();
        }
        String content = payload.getOrDefault("content", payload.getOrDefault("topic", ""));
        String platform = payload.getOrDefault("platform", "general");
        List<String> tags = aiCopilotService.suggestHashtags(content, platform);
        return ResponseEntity.ok(tags);
    }

    @PostMapping("/hooks")
    public ResponseEntity<?> generateHooks(@RequestBody Map<String, String> payload, Authentication auth) {
        if (isRateLimited(auth)) {
            return rateLimitResponse();
        }
        String topic = payload.getOrDefault("topic", "");
        String tone = payload.getOrDefault("tone", "viral");
        List<String> hooks = aiCopilotService.generateViralHooks(topic, tone);
        return ResponseEntity.ok(hooks);
    }

    private boolean isRateLimited(Authentication auth) {
        String key = (auth != null && auth.getName() != null) ? auth.getName() : "anonymous";
        long currentMinute = Instant.now().getEpochSecond() / 60;
        WindowCounter counter = rateLimits.computeIfAbsent(key, k -> new WindowCounter());
        synchronized (counter) {
            if (counter.windowEpochMinute != currentMinute) {
                counter.windowEpochMinute = currentMinute;
                counter.count.set(0);
            }
            return counter.count.incrementAndGet() > MAX_REQUESTS_PER_MINUTE;
        }
    }

    private ResponseEntity<Map<String, Object>> rateLimitResponse() {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of(
                "success", false,
                "message", "AI rate limit exceeded (max " + MAX_REQUESTS_PER_MINUTE + " requests/min). Please try again shortly."
        ));
    }
}
