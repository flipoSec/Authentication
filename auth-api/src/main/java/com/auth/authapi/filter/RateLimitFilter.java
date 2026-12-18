package com.auth.authapi.filter;

import com.auth.authapi.service.RateLimitService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    @Autowired
    private RateLimitService rateLimitService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String requestURI = request.getRequestURI();

        return requestURI.equals("/api/auth/resend-verification") == false
                && requestURI.equals("/api/auth/forgot-password") == false
                && requestURI.equals("/api/auth/reset-password") == false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String ipAddress = request.getRemoteAddr();
        boolean allowed = rateLimitService.isAllowed(ipAddress);
        if (allowed == false) {

            Long retryAfter = rateLimitService.getIpRetryAfterSeconds(ipAddress);
            response.setStatus(429);
            response.setContentType("application/json");

            if (retryAfter != null) {
                response.setHeader("Retry-After", String.valueOf(retryAfter));
            }
            response.getWriter().write(
                    "{\"message\":\"Too many requests. Try again later.\"}"
            );
            return;
        }
        filterChain.doFilter(request, response);
    }
}
