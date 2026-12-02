package com.company.office_admin.service;

import com.company.office_admin.dto.DashboardStatsDto;
import com.company.office_admin.entity.FollowerHistory;
import com.company.office_admin.entity.SocialAccount;
import com.company.office_admin.repository.FollowerHistoryRepository;
import com.company.office_admin.repository.SocialAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Production analytics synchronization service.
 * Periodically polls real platform APIs for OAuth-connected accounts and updates FollowerHistory snapshots.
 */
@Service
@Transactional
public class SocialAnalyticsSyncService {

    private static final Logger log = LoggerFactory.getLogger(SocialAnalyticsSyncService.class);

    private final SocialAccountRepository accountRepository;
    private final FollowerHistoryRepository historyRepository;
    private final SocialOAuthService oauthService;
    private final DashboardService dashboardService;
    private final RestTemplate restTemplate;

    public SocialAnalyticsSyncService(SocialAccountRepository accountRepository,
                                      FollowerHistoryRepository historyRepository,
                                      SocialOAuthService oauthService,
                                      DashboardService dashboardService) {
        this.accountRepository = accountRepository;
        this.historyRepository = historyRepository;
        this.oauthService = oauthService;
        this.dashboardService = dashboardService;
        this.restTemplate = new RestTemplate();
    }

    /**
     * Runs every 15 minutes in production to sync real OAuth channel metrics.
     */
    @Scheduled(fixedDelay = 900000)
    public void scheduledSync() {
        syncAllConnectedAccounts();
    }

    public DashboardStatsDto syncNow() {
        syncAllConnectedAccounts();
        return dashboardService.getDashboardStats();
    }

    @SuppressWarnings("unchecked")
    public void syncAllConnectedAccounts() {
        List<SocialAccount> accounts = accountRepository.findByConnectedTrue();
        if (accounts.isEmpty()) return;

        for (SocialAccount account : accounts) {
            if (!account.isOauthConnected() || account.getAccessToken() == null || account.getAccessToken().isBlank()) {
                continue;
            }
            SocialAccount fresh = oauthService.refreshAccessTokenIfNeeded(account);
            String badge = fresh.getBadgeClass() != null ? fresh.getBadgeClass().toLowerCase() : "";

            try {
                if ("instagram".equals(badge) && fresh.getExternalId() != null) {
                    Map<String, Object> res = restTemplate.getForObject(
                            "https://graph.facebook.com/v19.0/" + fresh.getExternalId() + "?fields=followers_count,media_count&access_token=" + fresh.getAccessToken(),
                            Map.class);
                    if (res != null && res.get("followers_count") instanceof Number n) {
                        fresh.setFollowersCount(n.longValue());
                    }
                } else if ("facebook".equals(badge) && fresh.getExternalId() != null) {
                    Map<String, Object> res = restTemplate.getForObject(
                            "https://graph.facebook.com/v19.0/" + fresh.getExternalId() + "?fields=followers_count,fan_count&access_token=" + fresh.getAccessToken(),
                            Map.class);
                    if (res != null) {
                        if (res.get("followers_count") instanceof Number n) fresh.setFollowersCount(n.longValue());
                        else if (res.get("fan_count") instanceof Number n) fresh.setFollowersCount(n.longValue());
                    }
                } else if ("twitter".equals(badge)) {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setBearerAuth(fresh.getAccessToken());
                    Map<String, Object> res = restTemplate.exchange(
                            "https://api.twitter.com/2/users/me?user.fields=public_metrics",
                            HttpMethod.GET, new HttpEntity<>(headers), Map.class).getBody();
                    Map<String, Object> data = res != null ? (Map<String, Object>) res.get("data") : null;
                    Map<String, Object> metrics = data != null ? (Map<String, Object>) data.get("public_metrics") : null;
                    if (metrics != null && metrics.get("followers_count") instanceof Number n) {
                        fresh.setFollowersCount(n.longValue());
                    }
                } else if ("youtube".equals(badge)) {
                    HttpHeaders headers = new HttpHeaders();
                    headers.setBearerAuth(fresh.getAccessToken());
                    Map<String, Object> res = restTemplate.exchange(
                            "https://www.googleapis.com/youtube/v3/channels?part=statistics&mine=true",
                            HttpMethod.GET, new HttpEntity<>(headers), Map.class).getBody();
                    List<Map<String, Object>> items = res != null ? (List<Map<String, Object>>) res.get("items") : null;
                    if (items != null && !items.isEmpty()) {
                        Map<String, Object> stats = (Map<String, Object>) items.get(0).get("statistics");
                        if (stats != null && stats.get("subscriberCount") != null) {
                            fresh.setFollowersCount(Long.parseLong(String.valueOf(stats.get("subscriberCount"))));
                        }
                    }
                }
                fresh.setUpdatedAt(LocalDateTime.now());
                accountRepository.save(fresh);
            } catch (Exception e) {
                log.warn("Analytics sync failed for {} ({}): {}", fresh.getPlatform(), fresh.getHandle(), e.getMessage());
            }
        }

        recordTodayFollowerSnapshot();
    }

    private void recordTodayFollowerSnapshot() {
        Long total = accountRepository.sumTotalFollowers();
        if (total == null || total <= 0) return;

        LocalDate today = LocalDate.now();
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MMM d");
        for (String tag : new String[]{"30d", "7d"}) {
            List<FollowerHistory> list = historyRepository.findByPeriodTagOrderByRecordedDateAsc(tag);
            if (list == null || list.isEmpty()) {
                historyRepository.save(new FollowerHistory(today.minusDays(1), tag, today.minusDays(1).format(dayFmt), total, total));
                historyRepository.save(new FollowerHistory(today, tag, "Today", total, total));
            } else {
                FollowerHistory last = list.get(list.size() - 1);
                if (today.equals(last.getRecordedDate()) || "Today".equalsIgnoreCase(last.getLabelText())) {
                    last.setCurrentFollowers(total);
                    historyRepository.save(last);
                } else {
                    historyRepository.save(new FollowerHistory(today, tag, "Today", total, last.getCurrentFollowers()));
                }
            }
        }
    }
}
