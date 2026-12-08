package com.surakshax.backend.config;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.util.Locale;
import java.util.UUID;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info", "/error").permitAll()
                        // ESP32 cloud endpoints: DeviceTokenFilter enforces X-Device-Token.
                        .requestMatchers(
                                "/api/v1/device/telemetry",
                                "/api/v1/device/commands",
                                "/api/v1/device/commands/**"
                        ).permitAll()
                        // Local LAN ingestion: open only when no device token is configured.
                        .requestMatchers(HttpMethod.POST, "/api/v1/sensors/readings").permitAll()
                        // Public read-only dashboard data. Every other /api/** route (buzzer,
                        // acknowledge, thresholds, simulation, serial, notifications) stays
                        // behind the dashboard login.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/safety/snapshot",
                                "/api/v1/safety/alerts",
                                "/api/v1/safety/risk-history",
                                "/api/v1/sensors/latest",
                                "/api/v1/sensors/history"
                        ).permitAll()
                        .requestMatchers("/api/**").hasRole("DASHBOARD")
                        .requestMatchers("/actuator/**").hasRole("DASHBOARD")
                        .anyRequest().permitAll())
                .httpBasic(Customizer.withDefaults())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                            response.getWriter().write("{\"error\":\"unauthorized\"}");
                        })
                        .accessDeniedHandler(forbiddenHandler()));
        return http.build();
    }

    @Bean
    UserDetailsService dashboardUserDetailsService(
            @Value("${suraksha.dashboard.username:}") String configuredUsername,
            @Value("${suraksha.dashboard.password:}") String configuredPassword) {
        String username = configuredUsername == null ? "" : configuredUsername.trim();
        boolean passwordBlank = configuredPassword == null || configuredPassword.isBlank();
        if (username.isEmpty() && passwordBlank) {
            log.warn("SURAKSHA_DASHBOARD_USER/PASSWORD are not configured; dashboard API login is disabled.");
            return new InMemoryUserDetailsManager(User.withUsername("dashboard-disabled")
                    .password("{noop}" + UUID.randomUUID())
                    .roles("DASHBOARD")
                    .build());
        }
        if (username.isEmpty() || passwordBlank) {
            throw new IllegalStateException(
                    "Set both SURAKSHA_DASHBOARD_USER and SURAKSHA_DASHBOARD_PASSWORD, or neither.");
        }
        if (isWeakPassword(configuredPassword)) {
            throw new IllegalStateException(
                    "SURAKSHA_DASHBOARD_PASSWORD must be at least 12 characters and must not be a placeholder.");
        }
        return new InMemoryUserDetailsManager(User.withUsername(username)
                .password("{noop}" + configuredPassword)
                .roles("DASHBOARD")
                .build());
    }

    private static boolean isWeakPassword(String password) {
        if (password.length() < 12) {
            return true;
        }
        String normalized = password.trim().toLowerCase(Locale.ROOT);
        return normalized.startsWith("change_me")
                || normalized.startsWith("changeme")
                || normalized.startsWith("paste_")
                || normalized.startsWith("replace_")
                || normalized.contains("placeholder");
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    private static AccessDeniedHandler forbiddenHandler() {
        return (request, response, accessDeniedException) -> {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.getWriter().write("{\"error\":\"forbidden\"}");
        };
    }
}
