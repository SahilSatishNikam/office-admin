package com.company.office_admin.security;

import com.company.office_admin.entity.User;
import com.company.office_admin.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collections;
import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final LoginAttemptService loginAttemptService;

    public CustomUserDetailsService(UserRepository userRepository,
                                    LoginAttemptService loginAttemptService) {
        this.userRepository = userRepository;
        this.loginAttemptService = loginAttemptService;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        String cleanInput = identifier != null ? identifier.trim() : "";

        // 1. Try case-insensitive username lookup first
        User user = userRepository.findByUsernameIgnoreCase(cleanInput).orElse(null);

        // 2. Fallback: support signing in with Email Address (disambiguating shared emails via active role tab)
        if (user == null && cleanInput.contains("@")) {
            List<User> byEmail = userRepository.findAllByEmailIgnoreCase(cleanInput);
            if (byEmail.size() == 1) {
                user = byEmail.get(0);
            } else if (byEmail.size() > 1) {
                String expectedAuthority = resolveExpectedAuthorityFromRequest();
                if (expectedAuthority != null) {
                    user = byEmail.stream()
                            .filter(u -> expectedAuthority.equalsIgnoreCase(u.getRole()))
                            .findFirst()
                            .orElse(byEmail.get(0));
                } else {
                    user = byEmail.get(0);
                }
            }
        }

        if (user == null) {
            throw new UsernameNotFoundException("User not found: " + cleanInput);
        }

        String role = user.getRole();
        if (role == null || role.isBlank()) {
            role = "ROLE_USER";
        } else if (!role.startsWith("ROLE_")) {
            role = "ROLE_" + role.toUpperCase().trim().replace(" ", "_");
        }

        boolean accountNonLocked = !loginAttemptService.isBlocked(cleanInput) && !loginAttemptService.isBlocked(user.getUsername());

        return new org.springframework.security.core.userdetails.User(
                user.getUsername(),
                user.getPassword(),
                user.isEnabled(),
                true,
                true,
                accountNonLocked,
                Collections.singletonList(new SimpleGrantedAuthority(role))
        );
    }

    private String resolveExpectedAuthorityFromRequest() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        HttpServletRequest req = attrs.getRequest();
        String selectedRole = req.getParameter("selectedRole");
        if (selectedRole == null || selectedRole.isBlank()) {
            return null;
        }
        return switch (selectedRole.trim().toLowerCase()) {
            case "admin" -> "ROLE_ADMIN";
            case "graphics", "designer" -> "ROLE_GRAPHIC_DESIGNER";
            case "video" -> "ROLE_VIDEO_DESIGNER";
            case "creator" -> "ROLE_CREATOR";
            default -> null;
        };
    }
}
