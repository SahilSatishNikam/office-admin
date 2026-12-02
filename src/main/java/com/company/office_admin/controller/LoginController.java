package com.company.office_admin.controller;

import com.company.office_admin.entity.User;
import com.company.office_admin.repository.UserRepository;
import jakarta.mail.internet.MimeMessage;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

@Controller
public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${app.notifications.email.from:notifications@company.com}")
    private String mailFrom;

    public LoginController(UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           @Autowired(required = false) JavaMailSender mailSender) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
    }

    @GetMapping("/login")
    public String showLoginPage(HttpServletRequest request) {
        request.getSession(true);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            return "redirect:/dashboard";
        }
        return "login";
    }

    @GetMapping("/forgot-password")
    public String showForgotPasswordPage() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String processForgotPassword(@RequestParam String email,
                                        HttpServletRequest request,
                                        RedirectAttributes redirectAttributes) {
        String cleanEmail = email != null ? email.trim().toLowerCase() : "";
        List<User> matchingUsers = userRepository.findAllByEmailIgnoreCase(cleanEmail);

        if (!matchingUsers.isEmpty()) {
            String baseUrl = request.getScheme() + "://" + request.getServerName()
                    + ((request.getServerPort() == 80 || request.getServerPort() == 443) ? "" : ":" + request.getServerPort());

            for (User user : matchingUsers) {
                byte[] tokenBytes = new byte[32];
                new SecureRandom().nextBytes(tokenBytes);
                String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);

                user.setResetToken(token);
                user.setResetTokenExpiresAt(LocalDateTime.now().plusMinutes(30));
                userRepository.save(user);

                String resetUrl = baseUrl + "/reset-password?token=" + token;
                sendResetEmail(user.getEmail(), user.getFullName() + " (" + user.getUsername() + ")", resetUrl);
            }
        }

        // Always return neutral confirmation to prevent email enumeration
        redirectAttributes.addFlashAttribute("successMessage",
                "If an account exists for that email address, a password reset link has been sent (valid for 30 minutes).");
        return "redirect:/forgot-password";
    }

    @GetMapping("/reset-password")
    public String showResetPasswordPage(@RequestParam(required = false) String token, Model model) {
        if (token == null || token.isBlank()) {
            model.addAttribute("errorMessage", "Invalid or missing password reset token.");
            return "reset-password";
        }
        Optional<User> userOpt = userRepository.findByResetToken(token.trim());
        if (userOpt.isEmpty() || userOpt.get().getResetTokenExpiresAt() == null
                || userOpt.get().getResetTokenExpiresAt().isBefore(LocalDateTime.now())) {
            model.addAttribute("errorMessage", "This password reset link is invalid or has expired.");
            return "reset-password";
        }
        model.addAttribute("token", token.trim());
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String processResetPassword(@RequestParam String token,
                                       @RequestParam String newPassword,
                                       @RequestParam String confirmPassword,
                                       RedirectAttributes redirectAttributes) {
        Optional<User> userOpt = userRepository.findByResetToken(token != null ? token.trim() : "");
        if (userOpt.isEmpty() || userOpt.get().getResetTokenExpiresAt() == null
                || userOpt.get().getResetTokenExpiresAt().isBefore(LocalDateTime.now())) {
            redirectAttributes.addFlashAttribute("errorMessage", "This password reset link is invalid or has expired.");
            return "redirect:/forgot-password";
        }

        if (newPassword == null || newPassword.length() < 8) {
            redirectAttributes.addFlashAttribute("errorMessage", "Password must be at least 8 characters long.");
            return "redirect:/reset-password?token=" + token;
        }
        if (!newPassword.equals(confirmPassword)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Passwords do not match.");
            return "redirect:/reset-password?token=" + token;
        }

        User user = userOpt.get();
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetToken(null);
        user.setResetTokenExpiresAt(null);
        userRepository.save(user);

        return "redirect:/login?reset=true";
    }

    private void sendResetEmail(String toEmail, String fullName, String resetUrl) {
        if (mailSender == null || mailUsername == null || mailUsername.isBlank()) {
            log.warn("SMTP mail is not configured; cannot send password reset email to '{}'. Configure MAIL_USERNAME and MAIL_PASSWORD in production.", toEmail);
            return;
        }
        try {
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, "UTF-8");
            helper.setFrom(mailFrom != null && !mailFrom.isBlank() ? mailFrom : mailUsername);
            helper.setTo(toEmail);
            helper.setSubject("CodeMetric - Reset Your Password");
            String body = "<div style='font-family:sans-serif;max-width:520px;margin:auto;padding:24px;border:1px solid #e2e8f0;border-radius:12px;'>"
                    + "<h2 style='color:#0f172a;margin-top:0;'>Password Reset Request</h2>"
                    + "<p style='color:#475569;'>Hello " + (fullName != null ? fullName : "there") + ",</p>"
                    + "<p style='color:#475569;'>Click the button below to choose a new password. This link expires in 30 minutes.</p>"
                    + "<p style='margin:24px 0;'><a href='" + resetUrl + "' style='background:#4f46e5;color:#ffffff;padding:12px 22px;border-radius:8px;text-decoration:none;font-weight:600;'>Reset Password</a></p>"
                    + "<p style='font-size:12px;color:#64748b;'>If you did not request this, you can safely ignore this email.</p>"
                    + "</div>";
            helper.setText(body, true);
            mailSender.send(msg);
            log.info("Password reset email dispatched to {}", toEmail);
        } catch (Exception e) {
            log.error("Failed to dispatch password reset email to {}: {}", toEmail, e.getMessage());
        }
    }
}
