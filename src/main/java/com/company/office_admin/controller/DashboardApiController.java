package com.company.office_admin.controller;

import com.company.office_admin.dto.ChartSeriesDto;
import com.company.office_admin.dto.CreatePostRequest;
import com.company.office_admin.dto.DashboardStatsDto;
import com.company.office_admin.dto.SearchResultDto;
import com.company.office_admin.entity.SocialAccount;
import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.service.DashboardService;
import com.company.office_admin.service.DynamicSimulationService;
import com.company.office_admin.service.NotificationDeliveryService;
import com.company.office_admin.service.SocialAnalyticsSyncService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardApiController {

    private final DashboardService dashboardService;
    private final NotificationDeliveryService deliveryService;
    private final SocialAnalyticsSyncService analyticsSyncService;
    private final Optional<DynamicSimulationService> dynamicSimulationService;

    public DashboardApiController(DashboardService dashboardService,
                                  NotificationDeliveryService deliveryService,
                                  SocialAnalyticsSyncService analyticsSyncService,
                                  Optional<DynamicSimulationService> dynamicSimulationService) {
        this.dashboardService = dashboardService;
        this.deliveryService = deliveryService;
        this.analyticsSyncService = analyticsSyncService;
        this.dynamicSimulationService = dynamicSimulationService;
    }

    @PostMapping("/sync-live")
    public ResponseEntity<Map<String, Object>> syncLiveAndBoost() {
        DashboardStatsDto stats = dynamicSimulationService.isPresent()
                ? dynamicSimulationService.get().boostLiveActivity()
                : analyticsSyncService.syncNow();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", dynamicSimulationService.isPresent()
                        ? "Live dev metrics synchronized successfully!"
                        : "Live channel analytics synchronized successfully!",
                "stats", stats
        ));
    }

    @PostMapping("/simulate-activity")
    public ResponseEntity<Map<String, Object>> simulateActivity() {
        if (dynamicSimulationService.isEmpty()) {
            return ResponseEntity.status(403).body(Map.of(
                    "success", false,
                    "message", "Simulation endpoint is disabled in production mode."
            ));
        }
        DashboardStatsDto stats = dynamicSimulationService.get().boostLiveActivity();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Live activity simulation cycle executed!",
                "stats", stats
        ));
    }

    @GetMapping("/stats")
    public ResponseEntity<DashboardStatsDto> getStats() {
        return ResponseEntity.ok(dashboardService.getDashboardStats());
    }

    @GetMapping("/accounts")
    public ResponseEntity<List<SocialAccount>> getAccounts() {
        return ResponseEntity.ok(dashboardService.getAllConnectedAccounts());
    }

    @GetMapping("/charts/follower-growth")
    public ResponseEntity<ChartSeriesDto> getFollowerGrowth(@RequestParam(defaultValue = "30d") String period) {
        return ResponseEntity.ok(dashboardService.getFollowerGrowthData(period));
    }

    @GetMapping("/charts/engagement")
    public ResponseEntity<Map<String, Object>> getEngagementOverview() {
        return ResponseEntity.ok(dashboardService.getEngagementOverviewData());
    }

    @GetMapping("/posts/recent")
    public ResponseEntity<List<SocialPost>> getRecentPosts(@RequestParam(defaultValue = "all") String platform) {
        return ResponseEntity.ok(dashboardService.getRecentPosts(platform));
    }

    @GetMapping("/posts/scheduled")
    public ResponseEntity<List<SocialPost>> getScheduledPosts() {
        return ResponseEntity.ok(dashboardService.getUpcomingScheduledPosts());
    }

    @PostMapping("/posts")
    public ResponseEntity<Map<String, Object>> createPost(@RequestBody CreatePostRequest request) {
        List<SocialPost> saved = dashboardService.createPost(request);
        DashboardStatsDto updatedStats = dashboardService.getDashboardStats();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Post created and saved successfully!",
                "createdCount", saved.size(),
                "posts", saved,
                "stats", updatedStats
        ));
    }

    @PostMapping("/posts/{id}/publish")
    public ResponseEntity<Map<String, Object>> publishNow(@PathVariable Long id) {
        boolean success = dashboardService.publishPostNow(id);
        if (success) {
            return ResponseEntity.ok(Map.of("success", true, "message", "Post published!"));
        }
        return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Post not found"));
    }

    @PostMapping("/posts/{id}/approve")
    public ResponseEntity<Map<String, Object>> approvePost(@PathVariable Long id) {
        boolean success = dashboardService.approvePost(id);
        if (success) {
            return ResponseEntity.ok(Map.of("success", true, "message", "Post approved and added to queue!"));
        }
        return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Post not found"));
    }

    @DeleteMapping("/posts/{id}")
    public ResponseEntity<Map<String, Object>> deletePost(@PathVariable Long id) {
        boolean success = dashboardService.deletePost(id);
        return ResponseEntity.ok(Map.of("success", success));
    }

    @GetMapping("/notifications")
    public ResponseEntity<Map<String, Object>> getNotifications() {
        return ResponseEntity.ok(Map.of(
                "notifications", dashboardService.getAllNotifications(),
                "unreadCount", dashboardService.getUnreadNotificationCount()
        ));
    }

    @PutMapping("/notifications/mark-read")
    public ResponseEntity<Map<String, Object>> markNotificationsRead() {
        dashboardService.markAllNotificationsRead();
        return ResponseEntity.ok(Map.of("success", true, "message", "All notifications marked as read"));
    }

    @DeleteMapping("/notifications/{id}")
    public ResponseEntity<Map<String, Object>> deleteNotification(@PathVariable Long id) {
        boolean deleted = dashboardService.deleteNotification(id);
        long newUnreadCount = dashboardService.getUnreadNotificationCount();
        return ResponseEntity.ok(Map.of(
                "success", deleted,
                "message", deleted ? "Notification permanently deleted" : "Notification not found",
                "unreadCount", newUnreadCount
        ));
    }

    @DeleteMapping("/notifications")
    public ResponseEntity<Map<String, Object>> clearAllNotifications() {
        dashboardService.clearAllNotifications();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "All notifications permanently cleared from database",
                "unreadCount", 0
        ));
    }

    @PostMapping("/notifications/test")
    public ResponseEntity<Map<String, Object>> testNotification(@RequestBody(required = false) Map<String, String> payload) {
        String email = payload != null ? payload.get("email") : null;
        String phone = payload != null ? payload.get("phone") : null;
        return ResponseEntity.ok(deliveryService.sendTestNotification(email, phone));
    }

    @GetMapping("/search")
    public ResponseEntity<SearchResultDto> search(@RequestParam(value = "q", defaultValue = "") String query) {
        return ResponseEntity.ok(dashboardService.search(query));
    }
}

