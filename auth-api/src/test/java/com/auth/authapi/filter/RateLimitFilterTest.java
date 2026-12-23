package com.auth.authapi.filter;

import com.auth.authapi.service.RateLimitService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitFilterTest {

    @Mock
    private RateLimitService rateLimitService;

    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private RateLimitFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        request.setRequestURI("/api/auth/resend-verification");
        request.setRemoteAddr("192.0.2.10");
        response = new MockHttpServletResponse();
    }

    @Test
    void bypassesRateLimitForRoutesOtherThanResendVerification() throws Exception {
        request.setRequestURI("/api/auth/profile");

        filter.doFilter(request, response, filterChain);

        verifyNoInteractions(rateLimitService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void continuesChainWhenResendRequestIsAllowed() throws Exception {
        when(rateLimitService.isAllowed("192.0.2.10")).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        verify(rateLimitService).isAllowed("192.0.2.10");
        verify(filterChain).doFilter(request, response);
        assertEquals(200, response.getStatus());
    }

    @Test
    void rateLimitsResetPasswordRequests() throws Exception {
        request.setRequestURI("/api/auth/reset-password");
        when(rateLimitService.isAllowed("192.0.2.10")).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        verify(rateLimitService).isAllowed("192.0.2.10");
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void returnsTooManyRequestsAndRetryAfterWhenResendIsDenied() throws Exception {
        when(rateLimitService.isAllowed("192.0.2.10")).thenReturn(false);
        when(rateLimitService.getIpRetryAfterSeconds("192.0.2.10")).thenReturn(45L);

        filter.doFilter(request, response, filterChain);

        assertEquals(429, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals("45", response.getHeader("Retry-After"));
        assertEquals(
                "{\"message\":\"Too many requests. Try again later.\"}",
                response.getContentAsString()
        );
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    void omitsRetryAfterHeaderWhenServiceHasNoRetryTime() throws Exception {
        when(rateLimitService.isAllowed("192.0.2.10")).thenReturn(false);
        when(rateLimitService.getIpRetryAfterSeconds("192.0.2.10")).thenReturn(null);

        filter.doFilter(request, response, filterChain);

        assertEquals(429, response.getStatus());
        assertNull(response.getHeader("Retry-After"));
        verify(filterChain, never()).doFilter(request, response);
    }
}
