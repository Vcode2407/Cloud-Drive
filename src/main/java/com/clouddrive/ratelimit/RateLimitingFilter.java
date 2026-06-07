package com.clouddrive.ratelimit;

import com.clouddrive.security.AppUserPrincipal;
import com.clouddrive.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@RequiredArgsConstructor
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final ClientIpResolver clientIpResolver;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/health")
                || path.startsWith("/actuator/prometheus")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || path.equals("/swagger-ui.html");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (!rateLimitService.enabled()) {
            filterChain.doFilter(request, response);
            return;
        }

        List<RateLimitDecision> decisions = new ArrayList<>();
        decisions.add(rateLimitService.checkIp(clientIpResolver.resolve(request)));

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AppUserPrincipal principal) {
            decisions.add(rateLimitService.checkUser(principal.getId().toString()));
        }

        RateLimitDecision rejected = decisions.stream()
                .filter(decision -> !decision.allowed())
                .findFirst()
                .orElse(null);
        if (rejected != null) {
            reject(response, request, rejected);
            return;
        }

        decisions.stream()
                .mapToLong(RateLimitDecision::remaining)
                .min()
                .ifPresent(remaining -> response.setHeader("X-RateLimit-Remaining", Long.toString(remaining)));
        filterChain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, HttpServletRequest request, RateLimitDecision decision) throws IOException {
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", Long.toString(decision.retryAfterSeconds()));
        response.setHeader("X-RateLimit-Scope", decision.scope());
        response.setHeader("X-RateLimit-Limit", Integer.toString(decision.limit()));
        response.getWriter().write("""
                {"timestamp":"%s","status":429,"error":"Too Many Requests","message":"Rate limit exceeded","path":"%s","violations":[]}
                """.formatted(Instant.now(), request.getRequestURI()));
    }
}
