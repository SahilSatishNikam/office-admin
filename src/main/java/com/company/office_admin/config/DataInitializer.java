package com.company.office_admin.config;

import com.company.office_admin.entity.User;
import com.company.office_admin.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.seed.demo-users:false}")
    private boolean seedDemoUsers;

    @Value("${app.admin.username:admin}")
    private String adminUsername;

    @Value("${app.admin.password:}")
    private String adminPassword;

    @Value("${app.admin.email:admin@company.com}")
    private String adminEmail;

    @Value("${app.designer.username:designer}")
    private String designerUsername;

    @Value("${app.designer.password:}")
    private String designerPassword;

    @Value("${app.designer.email:designer@company.com}")
    private String designerEmail;

    @Value("${app.video.username:videodesigner}")
    private String videoUsername;

    @Value("${app.video.password:}")
    private String videoPassword;

    @Value("${app.video.email:video@company.com}")
    private String videoEmail;

    @Value("${app.creator.username:creator}")
    private String creatorUsername;

    @Value("${app.creator.password:}")
    private String creatorPassword;

    @Value("${app.creator.email:creator@company.com}")
    private String creatorEmail;

    public DataInitializer(UserRepository userRepository,
                           PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        seedInitialUsersIfMissing();
    }

    /**
     * Seeds initial accounts ONLY if they do not already exist.
     * Existing user passwords, emails, and roles are never overwritten on restart.
     */
    private void seedInitialUsersIfMissing() {
        // 1. Bootstrap Master Admin if missing
        if (userRepository.findByUsername(adminUsername).isEmpty() && userRepository.count() == 0) {
            String rawPassword = adminPassword;
            boolean generated = false;
            if ((rawPassword == null || rawPassword.isBlank()) && seedDemoUsers) {
                rawPassword = "admin123";
            } else if (rawPassword == null || rawPassword.isBlank()) {
                rawPassword = generateSecureBootstrapPassword();
                generated = true;
            }

            User admin = new User(
                    adminUsername,
                    passwordEncoder.encode(rawPassword),
                    "Administrator",
                    adminEmail,
                    "ROLE_ADMIN",
                    "AD"
            );
            admin.setEmailNotificationsEnabled(true);
            admin.setSmsNotificationsEnabled(true);
            admin.setEnabled(true);
            userRepository.save(admin);

            if (generated) {
                log.warn("======================================================================");
                log.warn("BOOTSTRAP ADMIN CREATED -> username: '{}', temporary password: '{}'", adminUsername, rawPassword);
                log.warn("Please sign in and change this password immediately in /settings.");
                log.warn("======================================================================");
            } else {
                log.info("Initialized Master Admin account '{}' ({}).", adminUsername, adminEmail);
            }
        }

        // 2. Initialize team workspace accounts when explicitly configured OR when seedDemoUsers=true (dev profile)
        createUserIfMissing(designerUsername, resolvePassword(designerPassword, "designer123"), "Graphic Designer", designerEmail, "ROLE_GRAPHIC_DESIGNER", "GD");
        createUserIfMissing(videoUsername, resolvePassword(videoPassword, "video123"), "Video & Motion Designer", videoEmail, "ROLE_VIDEO_DESIGNER", "VD");
        createUserIfMissing(creatorUsername, resolvePassword(creatorPassword, "creator123"), "Content Creator", creatorEmail, "ROLE_CREATOR", "CC");
    }

    private String resolvePassword(String configuredPassword, String devFallback) {
        if (configuredPassword != null && !configuredPassword.isBlank()) {
            return configuredPassword;
        }
        return seedDemoUsers ? devFallback : null;
    }

    private void createUserIfMissing(String username, String rawPassword, String fullName, String email, String role, String initials) {
        if (rawPassword == null || rawPassword.isBlank()) {
            return;
        }
        if (userRepository.findByUsername(username).isEmpty()) {
            User user = new User(username, passwordEncoder.encode(rawPassword), fullName, email, role, initials);
            user.setEnabled(true);
            userRepository.save(user);
            log.info("Initialized workspace account '{}' ({} / {}).", username, email, role);
        }
    }

    private String generateSecureBootstrapPassword() {
        byte[] bytes = new byte[12];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
