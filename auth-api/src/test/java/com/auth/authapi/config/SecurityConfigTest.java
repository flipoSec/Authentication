package com.auth.authapi.config;

import com.auth.authapi.controller.AdminController;
import com.auth.authapi.controller.AuthController;
import com.auth.authapi.dto.AuthResponse;
import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import com.auth.authapi.filter.JwtAuthenticationFilter;
import com.auth.authapi.filter.RateLimitFilter;
import com.auth.authapi.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {AuthController.class, AdminController.class},
        properties = "spring.autoconfigure.exclude=org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration"
)
@Import(SecurityConfig.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private JWTService jwtService;

    @MockitoBean
    private RedisService redisService;

    @MockitoBean
    private RateLimitService rateLimitService;

    @Autowired
    @Qualifier("jwtFilterRegistration")
    private FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration;

    @Autowired
    @Qualifier("rateLimitFilterRegistration")
    private FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CorsConfigurationSource corsConfigurationSource;

    @Test
    void verifyPageShouldBePublic() throws Exception {
        mockMvc.perform(get("/api/auth/verify"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Verify your email")));
    }

    @Test
    void profileShouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/auth/profile"))
                .andExpect(status().isForbidden());
    }

    @Test
    void logoutShouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh-token\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordUpdateShouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post("/api/auth/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"current","newPassword":"new-password-123",
                                 "confirmNewPassword":"new-password-123"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void registrationIsPublic() throws Exception {
        User user = new User();
        user.setId(7L);
        user.setName("Test User");
        user.setEmail("user@example.com");
        when(authService.registerUser(any(User.class))).thenReturn(user);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test User","email":"user@example.com","password":"long-password"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.email").value("user@example.com"));

        verify(authService).registerUser(any(User.class));
    }

    @Test
    void refreshIsPublic() throws Exception {
        when(authService.refreshAccessToken("refresh-token"))
                .thenReturn(new AuthResponse("access-token", "new-refresh-token"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-token"));

        verify(authService).refreshAccessToken("refresh-token");
    }

    @Test
    void verificationPostIsPublic() throws Exception {
        mockMvc.perform(post("/api/auth/verify").param("token", "verification-token"))
                .andExpect(status().isOk())
                .andExpect(content().string("Email verified successfully. You can now login."));

        verify(authService).verifyEmail("verification-token");
    }

    @Test
    void resendVerificationIsPublicAndRateLimitFilterAllowsIt() throws Exception {
        when(rateLimitService.isAllowed(any(String.class))).thenReturn(true);

        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "If the account requires verification, a new email will be sent."));

        verify(authService).resendVerificationEmail("user@example.com");
    }

    @Test
    void resetPasswordIsPublic() throws Exception {
        when(rateLimitService.isAllowed(any(String.class))).thenReturn(true);

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"reset-token","newPassword":"new-password-123",
                                 "confirmPassword":"new-password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password reset successfully."));

        verify(authService).resetPassword(any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void userCannotAccessAdminDashboard() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanAccessDashboardWithoutCreatingSession() throws Exception {
        mockMvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string("Welcome to Admin Dashboard"))
                .andExpect(cookie().doesNotExist("JSESSIONID"))
                .andExpect(result -> assertNull(result.getRequest().getSession(false)));
    }

    @Test
    void validJwtAuthenticatesAdminRequest() throws Exception {
        User user = new User();
        user.setEmail("admin@example.com");
        user.setPassword("password-hash");
        user.setRole(Role.ADMIN);
        user.setTokenVersion(2);
        user.setEnabled(true);
        CustomUserDetails details = new CustomUserDetails(user);
        when(jwtService.extractEmail("valid-token")).thenReturn("admin@example.com");
        when(customUserDetailsService.loadUserByUsername("admin@example.com")).thenReturn(details);
        when(jwtService.validateToken("valid-token", details)).thenReturn(true);
        when(jwtService.extractTokenVersion("valid-token")).thenReturn(2);
        when(jwtService.extractJti("valid-token")).thenReturn("jti-123");
        when(redisService.isTokenRevoked("jti-123")).thenReturn(false);

        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(content().string("Welcome to Admin Dashboard"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        verify(redisService).isTokenRevoked("jti-123");
    }

    @Test
    void filterRegistrationBeansDisableServletRegistration() {
        assertFalse(jwtFilterRegistration.isEnabled());
        assertFalse(rateLimitFilterRegistration.isEnabled());
    }

    @Test
    void loginAcceptsJsonCredentialsWithoutBasicAuthentication() throws Exception {
        User user = new User();
        user.setEmail("user@example.com");
        user.setPassword(passwordEncoder.encode("short"));
        user.setRole(Role.USER);
        user.setEnabled(true);
        when(customUserDetailsService.loadUserByUsername("user@example.com"))
                .thenReturn(new CustomUserDetails(user));
        when(authService.loginUser("user@example.com"))
                .thenReturn(new AuthResponse("access-token", "refresh-token"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"short"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                .andExpect(cookie().doesNotExist("JSESSIONID"));

        verify(authService).loginUser("user@example.com");
    }

    @Test
    void loginRejectsWrongPasswordWithGenericUnauthorizedResponse() throws Exception {
        User user = new User();
        user.setEmail("user@example.com");
        user.setPassword(passwordEncoder.encode("correct-password"));
        user.setRole(Role.USER);
        user.setEnabled(true);
        when(customUserDetailsService.loadUserByUsername("user@example.com"))
                .thenReturn(new CustomUserDetails(user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        verify(authService, never()).loginUser(anyString());
    }

    @Test
    void loginRejectsUnknownEmailWithGenericUnauthorizedResponse() throws Exception {
        when(customUserDetailsService.loadUserByUsername("missing@example.com"))
                .thenThrow(new UsernameNotFoundException("User Not Found"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"missing@example.com","password":"password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        verify(authService, never()).loginUser(anyString());
    }

    @Test
    void loginRejectsDisabledAccountWithGenericUnauthorizedResponse() throws Exception {
        User user = new User();
        user.setEmail("user@example.com");
        user.setPassword(passwordEncoder.encode("correct-password"));
        user.setRole(Role.USER);
        user.setEnabled(false);
        when(customUserDetailsService.loadUserByUsername("user@example.com"))
                .thenReturn(new CustomUserDetails(user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"correct-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        verify(authService, never()).loginUser(anyString());
    }

    @Test
    void loginPreflightIsAllowedFromConfiguredFrontendOrigin() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Methods",
                        org.hamcrest.Matchers.containsString("POST")))
                .andExpect(header().string("Access-Control-Allow-Headers",
                        org.hamcrest.Matchers.containsString("content-type")))
                .andExpect(header().string("Access-Control-Max-Age", "3600"));
    }

    @Test
    void protectedEndpointPreflightIsProcessedBeforeAuthentication() throws Exception {
        mockMvc.perform(options("/api/auth/profile")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Headers",
                        org.hamcrest.Matchers.containsString("authorization")));
    }

    @Test
    void unapprovedOriginDoesNotReceiveCorsAccess() throws Exception {
        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://unapproved.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }

    @Test
    void corsConfigurationHasExplicitOriginMethodsHeadersAndNoCredentials() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/auth/login");
        CorsConfiguration cors = corsConfigurationSource.getCorsConfiguration(request);

        assertEquals(java.util.List.of("http://localhost:5173"), cors.getAllowedOrigins());
        assertEquals(java.util.List.of("GET", "POST", "PUT", "PATCH", "DELETE"),
                cors.getAllowedMethods());
        assertEquals(java.util.List.of("Authorization", "Content-Type", "Accept"),
                cors.getAllowedHeaders());
        assertEquals(Boolean.FALSE, cors.getAllowCredentials());
        assertEquals(3600L, cors.getMaxAge());
    }

    @Test
    void allowedOriginsAreTrimmedAndMustBeValidHttpOrigins() {
        assertEquals(
                java.util.List.of("http://localhost:5173", "https://frontend.example"),
                SecurityConfig.parseAllowedOrigins(
                        " http://localhost:5173 , https://frontend.example "
                )
        );
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.parseAllowedOrigins("http://localhost:5173,"));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.parseAllowedOrigins("https://frontend.example/path"));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.parseAllowedOrigins(" "));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.parseAllowedOrigins("ftp://frontend.example"));
        assertThrows(IllegalArgumentException.class,
                () -> SecurityConfig.parseAllowedOrigins("*"));
    }
}