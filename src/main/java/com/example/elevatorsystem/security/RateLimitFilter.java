package com.example.elevatorsystem.security;

import com.example.elevatorsystem.config.RateLimitProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window counter, keyed on the authenticated username when there is
 * one and the client IP otherwise.
 *
 * Note: Spring Security has no built-in rate limiter. This is a filter placed
 * inside the security chain, which is the usual approach. It is per-instance
 * and in-memory, so it does not hold across a cluster. For that, move the
 * counter into Redis (already a dependency) or use Bucket4j.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimitProperties properties;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(RateLimitProperties properties) {
        this.properties = properties;
    }

    private static final class Window {
        private Instant startedAt;
        private int count;

        private Window(Instant startedAt) {
            this.startedAt = startedAt;
            this.count = 0;
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.isEnabled();
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        String key = resolveKey(request);
        Instant now = Instant.now();

        Window window = windows.compute(key, (k, existing) -> {
            if (existing == null
                    || existing.startedAt.plusSeconds(properties.getWindowSeconds()).isBefore(now)) {
                return new Window(now);
            }
            return existing;
        });

        int used;
        synchronized (window) {
            window.count++;
            used = window.count;
        }

        int remaining = Math.max(0, properties.getCapacity() - used);
        response.setHeader("X-RateLimit-Limit", String.valueOf(properties.getCapacity()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (used > properties.getCapacity()) {
            log.warn("Rate limit exceeded for {} ({} requests in {}s window)",
                    key, used, properties.getWindowSeconds());

            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", String.valueOf(properties.getWindowSeconds()));
            response.getWriter().write(String.format(
                    "{\"status\":429,\"error\":\"Too many requests\",\"messages\":[\"Limit is %d requests per %d seconds\"]}",
                    properties.getCapacity(), properties.getWindowSeconds()));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String resolveKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal())) {
            return "user:" + authentication.getName();
        }
        return "ip:" + request.getRemoteAddr();
    }
}
