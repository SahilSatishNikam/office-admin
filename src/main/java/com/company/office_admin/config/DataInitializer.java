package com.company.office_admin.config;

import com.company.office_admin.entity.*;
import com.company.office_admin.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final SocialAccountRepository accountRepository;
    private final SocialPostRepository postRepository;
    private final FollowerHistoryRepository historyRepository;
    private final NotificationRepository notificationRepository;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.password:admin123}")
    private String adminPassword;

    @Value("${app.admin.email:admin@company.com}")
    private String adminEmail;

    @Value("${app.designer.username:designer}")
    private String designerUsername;

    @Value("${app.designer.password:designer123}")
    private String designerPassword;

    @Value("${app.designer.email:designer@company.com}")
    private String designerEmail;

    @Value("${app.video.username:videodesigner}")
    private String videoUsername;

    @Value("${app.video.password:video123}")
    private String videoPassword;

    @Value("${app.video.email:video@company.com}")
    private String videoEmail;

    @Value("${app.creator.username:creator}")
    private String creatorUsername;

    @Value("${app.creator.password:creator123}")
    private String creatorPassword;

    @Value("${app.creator.email:creator@company.com}")
    private String creatorEmail;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           SocialAccountRepository accountRepository,
                           SocialPostRepository postRepository,
                           FollowerHistoryRepository historyRepository,
                           NotificationRepository notificationRepository) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.accountRepository = accountRepository;
        this.postRepository = postRepository;
        this.historyRepository = historyRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    public void run(String... args) {
        seedUsers();
        seedSocialAccountsIfEmpty();
        seedFollowerHistoryIfEmpty();
        seedSocialPostsIfEmpty();
        seedNotificationsIfEmpty();
    }

    private void seedUsers() {
        // 1. Admin User (Master Admin with Full Control)
        User admin = userRepository.findByUsername(adminUsername).orElseGet(() -> new User(
                adminUsername,
                passwordEncoder.encode(adminPassword),
                "Administrator",
                adminEmail,
                "ROLE_ADMIN",
                "AD"
        ));
        admin.setRole("ROLE_ADMIN");
        admin.setEmail(adminEmail);
        admin.setPhoneNumber("+1 (555) 234-5678");
        admin.setEmailNotificationsEnabled(true);
        admin.setSmsNotificationsEnabled(true);
        admin.setPassword(passwordEncoder.encode(adminPassword));
        admin.setEnabled(true);
        userRepository.save(admin);

        // 2. Graphic Designer User (Graphic Studio Workspace Only)
        User designer = userRepository.findByUsername(designerUsername).orElseGet(() -> new User(
                designerUsername,
                passwordEncoder.encode(designerPassword),
                "Graphic Designer",
                designerEmail,
                "ROLE_GRAPHIC_DESIGNER",
                "GD"
        ));
        designer.setRole("ROLE_GRAPHIC_DESIGNER");
        designer.setFullName("Graphic Designer");
        designer.setAvatarInitials("GD");
        designer.setPassword(passwordEncoder.encode(designerPassword));
        designer.setEnabled(true);
        userRepository.save(designer);

        // 3. Video & Motion Designer User (Video Studio Workspace Only)
        User videoDesigner = userRepository.findByUsername(videoUsername).orElseGet(() -> new User(
                videoUsername,
                passwordEncoder.encode(videoPassword),
                "Video & Motion Designer",
                videoEmail,
                "ROLE_VIDEO_DESIGNER",
                "VD"
        ));
        videoDesigner.setRole("ROLE_VIDEO_DESIGNER");
        videoDesigner.setFullName("Video & Motion Designer");
        videoDesigner.setAvatarInitials("VD");
        videoDesigner.setPassword(passwordEncoder.encode(videoPassword));
        videoDesigner.setEnabled(true);
        userRepository.save(videoDesigner);

        // 4. Creator User (Creator Studio Workspace Only)
        User creator = userRepository.findByUsername(creatorUsername).orElseGet(() -> new User(
                creatorUsername,
                passwordEncoder.encode(creatorPassword),
                "Content Creator",
                creatorEmail,
                "ROLE_CREATOR",
                "CC"
        ));
        creator.setRole("ROLE_CREATOR");
        creator.setPassword(passwordEncoder.encode(creatorPassword));
        creator.setEnabled(true);
        userRepository.save(creator);
    }

    private void seedSocialAccountsIfEmpty() {
        if (accountRepository.count() > 0) return;

        SocialAccount linkedIn = new SocialAccount(
                "LinkedIn", "@company-technologies", 24850L, 5.4, 4.9, 42, "linkedin", "#0A66C2", true
        );
        linkedIn.setProfileUrl("https://linkedin.com/company/codemetric");
        linkedIn.setOauthConnected(true);
        accountRepository.save(linkedIn);

        SocialAccount instagram = new SocialAccount(
                "Instagram", "@company.hq", 58400L, 8.1, 6.7, 86, "instagram", "#E1306C", true
        );
        instagram.setProfileUrl("https://instagram.com/codemetric");
        instagram.setOauthConnected(true);
        accountRepository.save(instagram);

        SocialAccount twitter = new SocialAccount(
                "X (Twitter)", "@company_live", 36200L, 3.2, 3.8, 128, "twitter", "#1DA1F2", true
        );
        twitter.setProfileUrl("https://x.com/codemetric");
        twitter.setOauthConnected(true);
        accountRepository.save(twitter);

        SocialAccount youtube = new SocialAccount(
                "YouTube", "@CompanyEngineering", 19500L, 9.6, 7.2, 34, "youtube", "#FF0000", true
        );
        youtube.setProfileUrl("https://youtube.com/@codemetric");
        youtube.setOauthConnected(true);
        accountRepository.save(youtube);
    }

    private void seedFollowerHistoryIfEmpty() {
        if (historyRepository.count() > 0) return;

        LocalDate today = LocalDate.now();
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("MMM d");
        DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("MMM");

        // 1. 30-Day Timeline (10 interval points)
        long[] followers30d = {124500L, 126100L, 128400L, 130200L, 131800L, 133500L, 135200L, 136800L, 137900L, 138950L};
        long[] prevFollowers30d = {110000L, 112000L, 114200L, 116500L, 118000L, 119800L, 121500L, 122900L, 123800L, 124500L};

        for (int i = 0; i < 10; i++) {
            int daysAgo = (9 - i) * 3;
            LocalDate d = today.minusDays(daysAgo);
            String label = (i == 9) ? "Today" : d.format(dayFmt);
            historyRepository.save(new FollowerHistory(d, "30d", label, followers30d[i], prevFollowers30d[i]));
        }

        // 2. 7-Day Timeline (7 points)
        long[] followers7d = {136800L, 137150L, 137500L, 137900L, 138300L, 138650L, 138950L};
        long[] prevFollowers7d = {128500L, 128900L, 129300L, 129700L, 130100L, 130500L, 130900L};

        for (int i = 0; i < 7; i++) {
            int daysAgo = 6 - i;
            LocalDate d = today.minusDays(daysAgo);
            String label = (i == 6) ? "Today" : d.format(dayFmt);
            historyRepository.save(new FollowerHistory(d, "7d", label, followers7d[i], prevFollowers7d[i]));
        }

        // 3. 90-Day Timeline (10 points)
        long[] followers90d = {102000L, 106500L, 111000L, 115800L, 120400L, 125100L, 129800L, 133500L, 136800L, 138950L};
        long[] prevFollowers90d = {88000L, 91500L, 95000L, 98800L, 102400L, 106100L, 110800L, 114500L, 117800L, 120500L};

        for (int i = 0; i < 10; i++) {
            int daysAgo = (9 - i) * 10;
            LocalDate d = today.minusDays(daysAgo);
            String label = (i == 9) ? "Today" : d.format(dayFmt);
            historyRepository.save(new FollowerHistory(d, "90d", label, followers90d[i], prevFollowers90d[i]));
        }

        // 4. 1-Year Timeline (12 points)
        long[] followers1y = {78000L, 82500L, 87000L, 92000L, 97500L, 103000L, 109000L, 115000L, 121000L, 127000L, 133000L, 138950L};
        long[] prevFollowers1y = {55000L, 58000L, 62000L, 66000L, 70000L, 74500L, 79000L, 83500L, 88000L, 93000L, 98000L, 103000L};

        for (int i = 0; i < 12; i++) {
            int monthsAgo = 11 - i;
            LocalDate d = today.minusMonths(monthsAgo);
            String label = d.format(monthFmt);
            historyRepository.save(new FollowerHistory(d, "1y", label, followers1y[i], prevFollowers1y[i]));
        }
    }

    private void seedSocialPostsIfEmpty() {
        if (postRepository.count() > 0) return;

        LocalDateTime now = LocalDateTime.now();

        // 1. Published Post 1: Instagram (4 hours ago)
        SocialPost p1 = new SocialPost(
                "Instagram", "instagram", "@company.hq",
                "5 productivity hacks for social media managers 🚀",
                "Save this for your next sprint! Stop manually context-switching between 4 dashboards. CodeMetric unifies scheduling, cross-platform analytics, and creative asset handoffs into one seamless workflow. Link in bio for free beta access!",
                "Video", "PUBLISHED",
                now.minusHours(5), now.minusHours(4),
                2140L, 186L, 310L, 34200L, 7.7
        );
        p1.setMediaUrl("https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?w=800&q=80");
        postRepository.save(p1);

        // 2. Published Post 2: LinkedIn (Yesterday)
        SocialPost p2 = new SocialPost(
                "LinkedIn", "linkedin", "@company-technologies",
                "Announcing CodeMetric 2.0: Full social automation & real-time analytics",
                "We are thrilled to launch the new CodeMetric 2.0 platform. From unified cross-platform scheduling to instant AI-powered engagement analytics, our team built this to empower modern creators and marketing teams. Check out the full breakdown below!",
                "Carousel", "PUBLISHED",
                now.minusDays(1).minusHours(2), now.minusDays(1),
                1480L, 192L, 84L, 28400L, 6.2
        );
        p2.setMediaUrl("https://images.unsplash.com/photo-1557804506-669a67965ba0?w=800&q=80");
        postRepository.save(p2);

        // 3. Published Post 3: X / Twitter (2 days ago)
        SocialPost p3 = new SocialPost(
                "X (Twitter)", "twitter", "@company_live",
                "Speed matters. CodeMetric now syncs metrics in under 200ms.",
                "Fast software feels like a superpower. Our new background streaming pipeline cuts latency to sub-second updates across all connected social channels. Thread on how we built it 🧵👇",
                "Thread", "PUBLISHED",
                now.minusDays(2).minusHours(1), now.minusDays(2),
                980L, 114L, 286L, 21500L, 6.4
        );
        postRepository.save(p3);

        // 4. Published Post 4: YouTube (4 days ago)
        SocialPost p4 = new SocialPost(
                "YouTube", "youtube", "@CompanyEngineering",
                "Complete Walkthrough: Automating Your Social Media Workflow in 2026",
                "In this comprehensive guide, we demonstrate how to schedule posts, manage graphic assets, coordinate video reels, and monitor live engagement metrics across four major networks.",
                "Video", "PUBLISHED",
                now.minusDays(4).minusHours(3), now.minusDays(4),
                1850L, 142L, 98L, 24100L, 8.7
        );
        p4.setMediaUrl("https://images.unsplash.com/photo-1550745165-9bc0b252726f?w=800&q=80");
        postRepository.save(p4);

        // 5. Published Post 5: Instagram (6 days ago)
        SocialPost p5 = new SocialPost(
                "Instagram", "instagram", "@company.hq",
                "Behind the design: Designing the future of collaborative workspaces",
                "A peek behind the curtain at our product design studio. Modern interfaces need speed, beauty, and zero cognitive friction. Which layout do you prefer? Drop a 1 or 2 below! #design #uiux #workspace",
                "Single Image", "PUBLISHED",
                now.minusDays(6).minusHours(1), now.minusDays(6),
                3240L, 348L, 215L, 46800L, 8.1
        );
        p5.setMediaUrl("https://images.unsplash.com/photo-1542744094-3a31f272c490?w=800&q=80");
        postRepository.save(p5);

        // 6. Scheduled Post 1: LinkedIn (Tomorrow at 10:00 AM)
        SocialPost s1 = new SocialPost(
                "LinkedIn", "linkedin", "@company-technologies",
                "Q4 Growth Strategy: 3 levers driving organic audience retention",
                "Retention is the ultimate growth hack. Here are the 3 data-backed patterns our analytics team uncovered across 50,000+ social interactions in our latest enterprise study.",
                "Single Image", "SCHEDULED",
                now.plusDays(1).withHour(10).withMinute(0).withSecond(0), null,
                0L, 0L, 0L, 0L, 0.0
        );
        s1.setMediaUrl("https://images.unsplash.com/photo-1460925895917-afdab827c52f?w=800&q=80");
        s1.setRemindEmail(true);
        s1.setRemindSms(true);
        s1.setRecipientEmail("admin@company.com");
        s1.setRecipientPhone("+1 (555) 234-5678");
        s1.setReminderMinutesBefore(15);
        postRepository.save(s1);

        // 7. Scheduled Post 2: X / Twitter (In 2 days at 2:30 PM)
        SocialPost s2 = new SocialPost(
                "X (Twitter)", "twitter", "@company_live",
                "Weekend Dev Challenge: Open-source social pipeline demo",
                "Building a live dashboard? Here are 5 architectural patterns to guarantee zero downtime and real-time metric synchronization. Live demo code linked below 💻",
                "Thread", "SCHEDULED",
                now.plusDays(2).withHour(14).withMinute(30).withSecond(0), null,
                0L, 0L, 0L, 0L, 0.0
        );
        s2.setRemindEmail(true);
        s2.setRemindSms(false);
        s2.setReminderMinutesBefore(30);
        postRepository.save(s2);

        // 8. Scheduled Post 3: YouTube (In 3 days at 5:00 PM)
        SocialPost s3 = new SocialPost(
                "YouTube", "youtube", "@CompanyEngineering",
                "Mastering Short-Form Video: Vertical Reels & Shorts Framework",
                "Live tutorial premiere on crafting high-retention video intros and seamless loops. Learn how our motion designers produce 60fps animations in record time.",
                "Video", "SCHEDULED",
                now.plusDays(3).withHour(17).withMinute(0).withSecond(0), null,
                0L, 0L, 0L, 0L, 0.0
        );
        s3.setMediaUrl("https://images.unsplash.com/photo-1574717024653-61fd2cf4d44d?w=800&q=80");
        s3.setRemindEmail(true);
        s3.setRemindSms(true);
        s3.setReminderMinutesBefore(15);
        postRepository.save(s3);
    }

    private void seedNotificationsIfEmpty() {
        if (notificationRepository.count() > 0) return;

        notificationRepository.save(new Notification(
                "Viral Traction Alert",
                "Your Instagram Reel reached 34,200 organic impressions in the last 4 hours.",
                "trend"
        ));
        notificationRepository.save(new Notification(
                "Channel Milestone",
                "Instagram account @company.hq crossed 58,000 followers!",
                "milestone"
        ));
        notificationRepository.save(new Notification(
                "Scheduled Queue Active",
                "3 upcoming posts scheduled with automated SMS & Email reminders enabled.",
                "schedule"
        ));
    }
}
