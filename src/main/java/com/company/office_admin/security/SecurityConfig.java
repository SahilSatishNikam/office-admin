package com.company.office_admin.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final LoginAttemptService loginAttemptService;

    @Value("${app.security.http-basic.enabled:false}")
    private boolean httpBasicEnabled;

    public SecurityConfig(LoginAttemptService loginAttemptService) {
        this.loginAttemptService = loginAttemptService;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        if (httpBasicEnabled) {
            http.httpBasic(org.springframework.security.config.Customizer.withDefaults());
        }

        http
            .headers(headers -> headers
                .frameOptions(frame -> frame.sameOrigin())
                .referrerPolicy(ref -> ref.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/css/**", "/js/**", "/images/**", "/webjars/**", "/uploads/**", "/login", "/forgot-password", "/reset-password", "/actuator/health").permitAll()
                .requestMatchers("/actuator/**").hasRole("ADMIN")

                // 1. Master Admin Only Web Sections
                .requestMatchers("/accounts/**", "/channels/**", "/oauth2/**", "/analytics/**", "/reports/**", "/settings/**").hasRole("ADMIN")

                // 2. Sensitive Content & System Actions: Publishing, Approving, and Deleting are strictly Admin Only
                .requestMatchers(HttpMethod.POST, "/content/*/publish", "/content/*/approve", "/content/*/delete").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/dashboard/posts/*/publish", "/api/dashboard/posts/*/approve").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/dashboard/posts/*", "/api/folders/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/folders/*").hasRole("ADMIN")

                // 3. Graphic Designer Access (Graphic Studio & Assets)
                .requestMatchers("/api/folders/graphics/**", "/api/folders/designer/**").hasAnyRole("ADMIN", "GRAPHIC_DESIGNER", "DESIGNER")

                // 4. Video & Motion Designer Access (Video Studio, Reels & Shorts)
                .requestMatchers("/api/folders/video/**").hasAnyRole("ADMIN", "VIDEO_DESIGNER")

                // 5. Creator Access (Creator Studio & AI Copilot)
                .requestMatchers("/api/folders/creator/**", "/api/ai/**").hasAnyRole("ADMIN", "CREATOR")

                // 6. Common dashboard, calendar, content browsing, and general API endpoints
                .requestMatchers("/", "/dashboard", "/content", "/calendar", "/api/**").authenticated()
                .anyRequest().authenticated()
            )
            .formLogin(login -> login
                .loginPage("/login")
                .loginProcessingUrl("/login")
                .successHandler((request, response, authentication) -> {
                    loginAttemptService.loginSucceeded(authentication.getName());
                    response.sendRedirect("/dashboard");
                })
                .failureHandler((request, response, exception) -> {
                    String username = request.getParameter("username");
                    if (exception instanceof LockedException || loginAttemptService.isBlocked(username)) {
                        response.sendRedirect("/login?locked=true");
                    } else {
                        loginAttemptService.loginFailed(username);
                        if (loginAttemptService.isBlocked(username)) {
                            response.sendRedirect("/login?locked=true");
                        } else {
                            response.sendRedirect("/login?error=true");
                        }
                    }
                })
                .permitAll()
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout=true")
                .invalidateHttpSession(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            )
            .exceptionHandling(ex -> ex
                .accessDeniedPage("/dashboard?denied=true")
            );

        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
