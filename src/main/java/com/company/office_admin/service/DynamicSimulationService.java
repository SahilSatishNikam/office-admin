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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;

@Service
@Transactional
public class DynamicSimulationService {

    private static final Logger log = LoggerFactory.getLogger(DynamicSimulationService.class);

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
     * Executes every 12 seconds in the background to simulate authentic live social media activity:
     * 1. Increments impressions/reach, likes, comments, and shares on published posts.
     * 2. Recalculates live engagement rates.
     * 3. Incrementally grows organic followers on connected accounts.
     * 4. Updates today's timeline entries in FollowerHistory.
     * 5. Dispatches occasional milestone alerts.
     */
    @Scheduled(fixedRate = 12000)
    public void simulateLiveEngagementAndFollowers() {
        tickCounter++;

        // 1. Organic Post Engagement Progression
        List<SocialPost> publishedPosts = postRepository.findByStatusOrderByPublishedAtDesc("PUBLISHED");
        if (!publishedPosts.isEmpty()) {
            // Pick up to 6 published posts to accrue organic activity
            int countToUpdate = Math.min(6, publishedPosts.size());
            for (int i = 0; i < countToUpdate; i++) {
                SocialPost post = publishedPosts.get(i);
                long currentReach = post.getReachCount() != null ? post.getReachCount() : 0L;
                long currentLikes = post.getLikesCount() != null ? post.getLikesCount() : 0L;
                long currentComments = post.getCommentsCount() != null ? post.getCommentsCount() : 0L;
                long currentShares = post.getSharesCount() != null ? post.getSharesCount() : 0L;

                // Organic increment based on platform characteristics
                long addReach = 4 + random.nextInt(16); // +4 to +19 impressions
                long addLikes = 1 + random.nextInt(4);   // +1 to +4 likes
                long addComments = random.nextDouble() < 0.35 ? 1 : 0; // 35% chance of comment
                long addShares = random.nextDouble() < 0.22 ? 1 : 0;   // 22% chance of share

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

        // 2. Incremental Follower Growth on Connected Accounts (every 24-36 seconds / 2-3 ticks)
        if (tickCounter % 3 == 0) {
            List<SocialAccount> accounts = accountRepository.findByConnectedTrue();
            if (!accounts.isEmpty()) {
                // Select a random active account to gain organic followers
                SocialAccount target = accounts.get(random.nextInt(accounts.size()));
                long addFollowers = 2 + random.nextInt(7); // +2 to +8 followers
                target.setFollowersCount(target.getFollowersCount() + addFollowers);
                target.setUpdatedAt(LocalDateTime.now());
                accountRepository.save(target);

                // Update today's follower history records
                updateTodayFollowerHistory();
            }
        }

        // 3. Occasional Dynamic Milestone Notifications (every ~60-72 seconds / 5-6 ticks)
        if (tickCounter % 6 == 0) {
            generateOccasionalNotification();
        }
    }

    /**
     * Updates or creates the 'Today' snapshot in FollowerHistory for 30d and 7d timelines.
     */
    public void updateTodayFollowerHistory() {
        Long total = accountRepository.sumTotalFollowers();
        if (total == null || total <= 0) return;

        LocalDate today = LocalDate.now();

        // Update '30d' today entry
        List<FollowerHistory> monthList = historyRepository.findByPeriodTagOrderByRecordedDateAsc("30d");
        if (monthList != null && !monthList.isEmpty()) {
            FollowerHistory lastEntry = monthList.get(monthList.size() - 1);
            if (today.equals(lastEntry.getRecordedDate()) || "Today".equalsIgnoreCase(lastEntry.getLabelText())) {
                lastEntry.setCurrentFollowers(total);
                historyRepository.save(lastEntry);
            }
        }

        // Update '7d' today entry
        List<FollowerHistory> weekList = historyRepository.findByPeriodTagOrderByRecordedDateAsc("7d");
        if (weekList != null && !weekList.isEmpty()) {
            FollowerHistory lastEntry = weekList.get(weekList.size() - 1);
            if (today.equals(lastEntry.getRecordedDate()) || "Today".equalsIgnoreCase(lastEntry.getLabelText())) {
                lastEntry.setCurrentFollowers(total);
                historyRepository.save(lastEntry);
            }
        }
    }

    /**
     * Dispatches authentic live system event notifications.
     */
    private void generateOccasionalNotification() {
        String[] events = {
                "Viral Traction: LinkedIn post just crossed 1,500 organic impressions!",
                "Audience Milestone: Instagram community reached a new high in active followers.",
                "High Engagement: Twitter update is trending with a 6.8% interaction rate.",
                "Live Pipeline: Next queued post is scheduled for automated publication."
        };
        String[] types = {"trend", "milestone", "trend", "schedule"};
        int idx = random.nextInt(events.length);

        Notification notification = new Notification("Live System Alert", events[idx], types[idx]);
        notificationRepository.save(notification);
    }

    /**
     * On-demand boost called when user clicks the "Sync" button or invokes the REST endpoint.
     * Instantly injects an organic surge and returns updated stats.
     */
    public DashboardStatsDto boostLiveActivity() {
        // Boost published posts
        List<SocialPost> publishedPosts = postRepository.findByStatusOrderByPublishedAtDesc("PUBLISHED");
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

        // Boost connected accounts
        List<SocialAccount> accounts = accountRepository.findByConnectedTrue();
        for (SocialAccount sa : accounts) {
            long addFollowers = 3 + random.nextInt(10);
            sa.setFollowersCount(sa.getFollowersCount() + addFollowers);
            sa.setUpdatedAt(LocalDateTime.now());
            accountRepository.save(sa);
        }

        updateTodayFollowerHistory();

        notificationRepository.save(new Notification(
                "Live Sync Boosted",
                "Instant engagement surge synchronized across all connected channels.",
                "trend"
        ));

        return dashboardService.getDashboardStats();
    }
}
