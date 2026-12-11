package com.auth.authapi.filter;

import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import com.auth.authapi.service.CustomUserDetails;
import com.auth.authapi.service.CustomUserDetailsService;
import com.auth.authapi.service.JWTService;
import com.auth.authapi.service.RedisService;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    private static final String EMAIL = "user@example.com";
    private static final String TOKEN = "jwt-token";
    private static final String JTI = "jwt-id";

    @Mock
    private CustomUserDetailsService userDetailsService;

    @Mock
    private JWTService jwtService;

    @Mock
    private RedisService redisService;

    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private JwtAuthenticationFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private CustomUserDetails userDetails;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + TOKEN);
        response = new MockHttpServletResponse();
        User user = new User();
        user.setEmail(EMAIL);
        user.setRole(Role.USER);
        user.setTokenVersion(3);
        user.setEnabled(true);
        userDetails = new CustomUserDetails(user);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatesValidUnrevokedTokenAndContinuesChain() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(true);
        when(jwtService.extractTokenVersion(TOKEN)).thenReturn(3);
        when(jwtService.extractJti(TOKEN)).thenReturn(JTI);
        when(redisService.isTokenRevoked(JTI)).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        UsernamePasswordAuthenticationToken authentication =
                (UsernamePasswordAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
        assertSame(userDetails, authentication.getPrincipal());
        assertTrue(authentication.isAuthenticated());
        assertEquals("ROLE_USER", authentication.getAuthorities().iterator().next().getAuthority());
        verify(redisService).isTokenRevoked(JTI);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void continuesWithoutAuthenticationWhenAuthorizationHeaderIsMissing() throws Exception {
        request = new MockHttpServletRequest();

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(jwtService, userDetailsService, redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void doesNotAuthenticateWhenJwtValidationRejectsToken() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(false);

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void catchesMalformedTokenAndContinuesWithoutAuthentication() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenThrow(new MalformedJwtException("invalid token"));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userDetailsService, redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void catchesExpiredTokenAndContinuesWithoutAuthentication() throws Exception {
        when(jwtService.extractEmail(TOKEN))
                .thenThrow(new ExpiredJwtException(null, null, "token expired"));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(userDetailsService, redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void catchesUnknownUserAndContinuesWithoutAuthentication() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL))
                .thenThrow(new UsernameNotFoundException("User Not Found"));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void rejectsTokenWithOutdatedVersion() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(true);
        when(jwtService.extractTokenVersion(TOKEN)).thenReturn(2);

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(redisService);
        verify(jwtService, never()).extractJti(TOKEN);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void rejectsTokenWithoutJti() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(true);
        when(jwtService.extractTokenVersion(TOKEN)).thenReturn(3);
        when(jwtService.extractJti(TOKEN)).thenReturn(" ");

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verifyNoInteractions(redisService);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void rejectsRevokedToken() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(true);
        when(jwtService.extractTokenVersion(TOKEN)).thenReturn(3);
        when(jwtService.extractJti(TOKEN)).thenReturn(JTI);
        when(redisService.isTokenRevoked(JTI)).thenReturn(true);

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(redisService).isTokenRevoked(JTI);
        verify(filterChain).doFilter(request, response);
    }

    @Test
    void returnsServiceUnavailableAndStopsChainWhenRedisFails() throws Exception {
        when(jwtService.extractEmail(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(userDetails);
        when(jwtService.validateToken(TOKEN, userDetails)).thenReturn(true);
        when(jwtService.extractTokenVersion(TOKEN)).thenReturn(3);
        when(jwtService.extractJti(TOKEN)).thenReturn(JTI);
        when(redisService.isTokenRevoked(JTI))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));

        filter.doFilter(request, response, filterChain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals(503, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals(
                "{\"message\":\"Token revocation service is unavailable\"}",
                response.getContentAsString()
        );
        verify(filterChain, never()).doFilter(request, response);
    }
}
