package com.smartfinagent.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartfinagent.dto.ErrorResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Duration ONE_MINUTE = Duration.ofMinutes(1);

    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;
    private final int authPerMinute;
    private final int chatPerMinute;

    public RateLimitFilter(
            RateLimiterService rateLimiterService,
            ObjectMapper objectMapper,
            @Value("${app.security.rate-limit.auth-per-minute:20}") int authPerMinute,
            @Value("${app.security.rate-limit.chat-per-minute:20}") int chatPerMinute
    ) {
        this.rateLimiterService = rateLimiterService;
        this.objectMapper = objectMapper;
        this.authPerMinute = authPerMinute;
        this.chatPerMinute = chatPerMinute;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String path = request.getRequestURI();
        RateLimiterService.RateLimitDecision decision = null;

        if (path.startsWith("/api/auth/")) {
            String key = "auth:" + resolveClientIp(request);
            decision = rateLimiterService.tryAcquire(key, authPerMinute, ONE_MINUTE);
        } else if ("/api/chat".equals(path)) {
            String key = "chat:" + resolveActorKey(request);
            decision = rateLimiterService.tryAcquire(key, chatPerMinute, ONE_MINUTE);
        }

        if (decision != null && !decision.allowed()) {
            writeTooManyRequests(request, response, decision.retryAfterSeconds());
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String resolveActorKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt && jwt.getSubject() != null) {
            return jwt.getSubject();
        }
        return resolveClientIp(request);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null && !remoteAddr.isBlank() ? remoteAddr : "unknown";
    }

    private void writeTooManyRequests(
            HttpServletRequest request,
            HttpServletResponse response,
            long retryAfterSeconds
    ) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));

        ErrorResponse body = new ErrorResponse(
                Instant.now(),
                HttpStatus.TOO_MANY_REQUESTS.value(),
                HttpStatus.TOO_MANY_REQUESTS.getReasonPhrase(),
                "Too many requests. Please try again later.",
                request.getRequestURI(),
                Map.of()
        );
        objectMapper.writeValue(response.getWriter(), body);
    }
}
