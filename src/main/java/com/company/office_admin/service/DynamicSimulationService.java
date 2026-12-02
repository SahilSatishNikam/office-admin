package com.company.office_admin.service;

import com.company.office_admin.dto.DashboardStatsDto;
import com.company.office_admin.entity.FollowerHistory;
import com.company.office_admin.entity.Notification;
import com.company.office_admin.entity.SocialAccount;
import com.company.office_admin.entity.SocialPost;
import com.company.office_admin.repository.FollowerHistoryRepository;
import com.company.office_admin.repository.NotificationRepository;
import com.company.office_admin.repository.SocialAccountRepository;
import com.company.office_admin.repository.SocialPostRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;

@Service
@Profile("dev")
@Transactional
public class DynamicSimulationService {

    private final SocialPostRepository postRepository;
    private final SocialAccountRepository accountRepository;
    private final FollowerHistoryRepository historyRepository;
    private final NotificationRepository notificationRepository;
    private final DashboardService dashboardService;
    private final Random random = new Random();

    private int tickCounter = 0;

    public DynamicSimulationService(SocialPostRepository postRepository,
                                    SocialAccountRepository accountRepository,
                                    FollowerHistoryRepository historyRepository,
                                    NotificationRepository notificationRepository,
                                    DashboardService dashboardService) {
        this.postRepository = postRepository;
        this.accountRepository = accountRepository;
        this.historyRepository = historyRepository;
        this.notificationRepository = notificationRepository;
        this.dashboardService = dashboardService;
    }

    /**
     * Executes every 12 seconds in the background to keep existing user-created
     * posts and connected accounts dynamically evolving without any hardcoded seed records.
     */
    @Scheduled(fixedRate = 12000)
    public void simulateLiveEngagementAndFollowers() {
        tickCounter++;

        List<SocialPost> publishedPosts = postRepository.findByStatusOrderByPublishedAtDesc("PUBLISHED");
        List<SocialAccount> accounts = accountRepository.findByConnectedTrue();

        if (publishedPosts.isEmpty() && accounts.isEmpty()) {
            return;
        }

        // 1. Organic Post Engagement Progression on actual published posts
        if (!publishedPosts.isEmpty()) {
            int countToUpdate = Math.min(6, publishedPosts.size());
            for (int i = 0; i < countToUpdate; i++) {
                SocialPost post = publishedPosts.get(i);
                long currentReach = post.getReachCount() != null ? post.getReachCount() : 0L;
                long currentLikes = post.getLikesCount() != null ? post.getLikesCount() : 0L;
                long currentComments = post.getCommentsCount() != null ? post.getCommentsCount() : 0L;
                long currentShares = post.getSharesCount() != null ? post.getSharesCount() : 0L;

                long addReach = 4 + random.nextInt(16);
                long addLikes = 1 + random.nextInt(4);
                long addComments = random.nextDouble() < 0.35 ? 1 : 0;
                long addShares = random.nextDouble() < 0.22 ? 1 : 0;

                post.setReachCount(currentReach + addReach);
                post.setLikesCount(currentLikes + addLikes);
                post.setCommentsCount(currentComments + addComments);
                post.setSharesCount(currentShares + addShares);

                long totalInteractions = post.getLikesCount() + post.getCommentsCount() + post.getSharesCount();
                double newEngRate = post.getReachCount() > 0
                        ? Math.min(25.0, ((double) totalInteractions / post.getReachCount()) * 100.0)
                        : 0.0;
                post.setEngagementRate(Math.round(newEngRate * 10.0) / 10.0);

                postRepository.save(post);
            }
        }

        // 2. Incremental Follower Growth on actual connected accounts
        if (tickCounter % 3 == 0 && !accounts.isEmpty()) {
            SocialAccount target = accounts.get(random.nextInt(accounts.size()));
            long baseFollowers = target.getFollowersCount() != null ? target.getFollowersCount() : 0L;
            long addFollowers = 2 + random.nextInt(7);
            long newFollowers = baseFollowers + addFollowers;
            target.setFollowersCount(newFollowers);

            double currentGrowth = target.getGrowthRate() != null ? target.getGrowthRate() : 0.0;
            double deltaPct = baseFollowers > 0 ? ((double) addFollowers / baseFollowers) * 100.0 : 0.1;
            target.setGrowthRate(Math.round((currentGrowth + Math.max(0.05, deltaPct)) * 10.0) / 10.0);
            target.setUpdatedAt(LocalDateTime.now());
            accountRepository.save(target);

            syncAccountMetrics(accounts, publishedPosts);
            recordOrUpdateTodayFollowerHistory();
        }

        // 3. Occasional Data-Driven Notifications from real posts or accounts
        if (tickCounter % 6 == 0) {
            generateDynamicNotification(publishedPosts, accounts);
        }
    }

    /**
     * Recomputes real postsCount and engagementRate on connected accounts from actual published posts.
     */
    private void syncAccountMetrics(List<SocialAccount> accounts, List<SocialPost> publishedPosts) {
        for (SocialAccount account : accounts) {
            String badge = account.getBadgeClass() != null ? account.getBadgeClass() : "";
            List<SocialPost> accountPosts = publishedPosts.stream()
                    .filter(p -> badge.equalsIgnoreCase(p.getPlatformClass()))
                    .toList();

            account.setPostsCount(accountPosts.size());
            if (!accountPosts.isEmpty()) {
                double avgEng = accountPosts.stream()
                        .mapToDouble(p -> p.getEngagementRate() != null ? p.getEngagementRate() : 0.0)
                        .average()
                        .orElse(0.0);
                account.setEngagementRate(Math.round(avgEng * 10.0) / 10.0);
            }
            accountRepository.save(account);
        }
    }

    /**
     * Creates or updates today's real FollowerHistory snapshots from connected accounts.
     */
    public void recordOrUpdateTodayFollowerHistory() {
        Long total = accountRepository.sumTotalFollowers();
        if (total == null || total <= 0) return;

        LocalDate today = LocalDate.now();
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MMM d");
        String[] tags = {"30d", "7d"};

        for (String tag : tags) {
            List<FollowerHistory> list = historyRepository.findByPeriodTagOrderByRecordedDateAsc(tag);
            if (list == null || list.isEmpty()) {
                LocalDate yesterday = today.minusDays(1);
                historyRepository.save(new FollowerHistory(yesterday, tag, yesterday.format(dayFmt), total, total));
                historyRepository.save(new FollowerHistory(today, tag, "Today", total, total));
            } else {
                FollowerHistory lastEntry = list.get(list.size() - 1);
                if (today.equals(lastEntry.getRecordedDate()) || "Today".equalsIgnoreCase(lastEntry.getLabelText())) {
                    lastEntry.setCurrentFollowers(total);
                    historyRepository.save(lastEntry);
                } else {
                    long prev = lastEntry.getCurrentFollowers();
                    historyRepository.save(new FollowerHistory(today, tag, "Today", total, prev));
                }
            }
        }
    }

    /**
     * Dispatches live notifications strictly derived from existing records in the database.
     */
    private void generateDynamicNotification(List<SocialPost> publishedPosts, List<SocialAccount> accounts) {
        if (!publishedPosts.isEmpty()) {
            SocialPost topPost = publishedPosts.get(random.nextInt(publishedPosts.size()));
            String titleSnippet = topPost.getTitle() != null && topPost.getTitle().length() > 32
                    ? topPost.getTitle().substring(0, 29) + "..."
                    : (topPost.getTitle() != null ? topPost.getTitle() : "Published Post");

            long reach = topPost.getReachCount() != null ? topPost.getReachCount() : 0L;
            double eng = topPost.getEngagementRate() != null ? topPost.getEngagementRate() : 0.0;

            notificationRepository.save(new Notification(
                    "Live Post Activity",
                    topPost.getPlatform() + " update \"" + titleSnippet + "\" reached " + reach + " impressions (" + eng + "% eng).",
                    "trend"
            ));
        } else if (!accounts.isEmpty()) {
            SocialAccount acc = accounts.get(random.nextInt(accounts.size()));
            long followers = acc.getFollowersCount() != null ? acc.getFollowersCount() : 0L;
            notificationRepository.save(new Notification(
                    "Audience Growth",
                    acc.getPlatform() + " (" + acc.getHandle() + ") is actively growing at " + followers + " followers.",
                    "milestone"
            ));
        }
    }

    /**
     * On-demand sync called when the user clicks the "Sync" button or calls /api/dashboard/sync-live.
     */
    public DashboardStatsDto boostLiveActivity() {
        List<SocialPost> publishedPosts = postRepository.findByStatusOrderByPublishedAtDesc("PUBLISHED");
        List<SocialAccount> accounts = accountRepository.findByConnectedTrue();

        if (publishedPosts.isEmpty() && accounts.isEmpty()) {
            return dashboardService.getDashboardStats();
        }

        for (SocialPost post : publishedPosts) {
            long addReach = 25 + random.nextInt(65);
            long addLikes = 4 + random.nextInt(12);
            long addComments = 1 + random.nextInt(4);
            long addShares = random.nextInt(3);

            post.setReachCount((post.getReachCount() != null ? post.getReachCount() : 0L) + addReach);
            post.setLikesCount((post.getLikesCount() != null ? post.getLikesCount() : 0L) + addLikes);
            post.setCommentsCount((post.getCommentsCount() != null ? post.getCommentsCount() : 0L) + addComments);
            post.setSharesCount((post.getSharesCount() != null ? post.getSharesCount() : 0L) + addShares);

            long total = post.getLikesCount() + post.getCommentsCount() + post.getSharesCount();
            double newEngRate = post.getReachCount() > 0 ? ((double) total / post.getReachCount()) * 100.0 : 0.0;
            post.setEngagementRate(Math.round(newEngRate * 10.0) / 10.0);
            postRepository.save(post);
        }

        for (SocialAccount sa : accounts) {
            long base = sa.getFollowersCount() != null ? sa.getFollowersCount() : 0L;
            long addFollowers = 3 + random.nextInt(10);
            sa.setFollowersCount(base + addFollowers);
            double prevGrowth = sa.getGrowthRate() != null ? sa.getGrowthRate() : 0.0;
            sa.setGrowthRate(Math.round((prevGrowth + 0.1) * 10.0) / 10.0);
            sa.setUpdatedAt(LocalDateTime.now());
            accountRepository.save(sa);
        }

        syncAccountMetrics(accounts, publishedPosts);
        recordOrUpdateTodayFollowerHistory();

        notificationRepository.save(new Notification(
                "Live Sync Completed",
                "Metrics synchronized across " + accounts.size() + " connected channel(s) and " + publishedPosts.size() + " live post(s).",
                "trend"
        ));

        return dashboardService.getDashboardStats();
    }
}
