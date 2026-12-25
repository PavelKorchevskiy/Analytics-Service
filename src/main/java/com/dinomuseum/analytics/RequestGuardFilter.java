package com.dinomuseum.analytics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Защита без Spring Security:
 *  - /api/**  — лимит размера тела и частоты запросов с одного IP;
 *  - /stats   — HTTP Basic (логин и пароль из STATS_USER / STATS_PASSWORD).
 */
@Component
public class RequestGuardFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED_IPS = 50_000;

    private final AnalyticsProperties props;
    /** IP → {минута, число запросов в эту минуту}. */
    private final ConcurrentHashMap<String, long[]> windows = new ConcurrentHashMap<>();

    public RequestGuardFilter(AnalyticsProperties props) {
        this.props = props;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI();

        if (path.startsWith("/api/")) {
            long length = request.getContentLengthLong();
            if ("POST".equals(request.getMethod())) {
                if (length < 0) {
                    response.sendError(411); // Length Required: без длины не знаем размер заранее
                    return;
                }
                if (length > props.maxBodyBytes()) {
                    response.sendError(413);
                    return;
                }
            }
            if (!allowRequest(clientIp(request))) {
                response.setHeader("Retry-After", "60");
                response.sendError(429);
                return;
            }
        } else if (path.equals("/stats") || path.startsWith("/stats/")) {
            if (props.statsPassword() == null || props.statsPassword().isBlank()) {
                response.setStatus(503);
                response.setContentType("text/plain;charset=UTF-8");
                response.getWriter().write("Отчёт выключен: задайте переменную STATS_PASSWORD.");
                return;
            }
            if (!isAuthorized(request.getHeader("Authorization"))) {
                response.setHeader("WWW-Authenticate", "Basic realm=\"analytics\", charset=\"UTF-8\"");
                response.sendError(401);
                return;
            }
        }

        chain.doFilter(request, response);
    }

    private boolean allowRequest(String ip) {
        long minute = System.currentTimeMillis() / 60_000;
        long[] w = windows.compute(ip, (k, v) ->
                (v == null || v[0] != minute) ? new long[]{minute, 1} : new long[]{minute, v[1] + 1});
        if (windows.size() > MAX_TRACKED_IPS) {
            windows.entrySet().removeIf(e -> e.getValue()[0] < minute);
        }
        return w[1] <= props.requestsPerMinute();
    }

    private String clientIp(HttpServletRequest request) {
        if (props.trustForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    private boolean isAuthorized(String header) {
        if (header == null || !header.startsWith("Basic ")) {
            return false;
        }
        String decoded;
        try {
            decoded = new String(Base64.getDecoder().decode(header.substring(6).trim()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return false;
        }
        String expected = props.statsUser() + ":" + props.statsPassword();
        // Сравнение за постоянное время, чтобы пароль нельзя было подбирать по задержке
        return MessageDigest.isEqual(
                decoded.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
