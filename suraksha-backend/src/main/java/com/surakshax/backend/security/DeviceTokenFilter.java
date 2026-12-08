package com.surakshax.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class DeviceTokenFilter extends OncePerRequestFilter {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();
    private static final String[] DEVICE_PATHS = {
            "/api/v1/device/telemetry",
            "/api/v1/device/commands",
            "/api/v1/device/commands/**"
    };
    // The legacy LAN ingestion route stays open for local hardware only when no device token is configured.
    private static final String[] OPTIONAL_DEVICE_PATHS = {
            "/api/v1/sensors/readings"
    };

    private final DeviceTokenAuth tokenAuth;

    public DeviceTokenFilter(DeviceTokenAuth tokenAuth) {
        this.tokenAuth = tokenAuth;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        for (String devicePath : DEVICE_PATHS) {
            if (PATH_MATCHER.match(devicePath, path)) {
                return false;
            }
        }
        for (String optionalPath : OPTIONAL_DEVICE_PATHS) {
            if (PATH_MATCHER.match(optionalPath, path)) {
                return !tokenAuth.isConfigured();
            }
        }
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!tokenAuth.isAuthorized(request.getHeader(DeviceTokenAuth.HEADER))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.getWriter().write("{\"error\":\"unauthorized\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }
}
