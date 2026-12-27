package com.auth.authapi.controller;

import com.auth.authapi.dto.AuthResponse;
import com.auth.authapi.dto.ChangePasswordRequest;
import com.auth.authapi.dto.ResetPasswordRequest;
import com.auth.authapi.entity.User;
import com.auth.authapi.enums.Role;
import com.auth.authapi.exception.EmailAlreadyExistsException;
import com.auth.authapi.exception.InvalidRefreshTokenException;
import com.auth.authapi.service.AuthService;
import com.auth.authapi.service.CustomUserDetailsService;
import com.auth.authapi.service.JWTService;
import com.auth.authapi.service.RateLimitService;
import com.auth.authapi.service.RedisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private AuthenticationManager authenticationManager;

    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private JWTService jwtService;

    @MockitoBean
    private RedisService redisService;

    @MockitoBean
    private RateLimitService rateLimitService;

    @Test
    void registerReturnsCreatedUserResponseAndDelegatesMappedUser() throws Exception {
        User registered = new User();
        registered.setId(8L);
        registered.setName("Test User");
        registered.setEmail("user@example.com");
        when(authService.registerUser(any(User.class))).thenReturn(registered);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test User","email":"user@example.com","password":"long-password"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8))
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value("user@example.com"));

        org.mockito.ArgumentCaptor<User> userCaptor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(authService).registerUser(userCaptor.capture());
        assertEquals("Test User", userCaptor.getValue().getName());
        assertEquals("user@example.com", userCaptor.getValue().getEmail());
        assertEquals("long-password", userCaptor.getValue().getPassword());
    }

    @Test
    void registerRejectsInvalidRequestBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","email":"not-an-email","password":"short"}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void registerMapsDuplicateEmailToConflict() throws Exception {
        when(authService.registerUser(any(User.class)))
                .thenThrow(new EmailAlreadyExistsException("Email already exist"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Test User","email":"user@example.com","password":"long-password"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Email already exist"));
    }

    @Test
    void loginAuthenticatesJsonCredentialsBeforeReturningTokens() throws Exception {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                        "user@example.com", null, java.util.List.of()));
        when(authService.loginUser("user@example.com"))
                .thenReturn(new AuthResponse("access-token", "refresh-token"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"correct-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"));

        org.mockito.ArgumentCaptor<Authentication> authenticationCaptor =
                org.mockito.ArgumentCaptor.forClass(Authentication.class);
        org.mockito.InOrder order = inOrder(authenticationManager, authService);
        order.verify(authenticationManager).authenticate(authenticationCaptor.capture());
        UsernamePasswordAuthenticationToken submittedCredentials =
                (UsernamePasswordAuthenticationToken) authenticationCaptor.getValue();
        assertEquals("user@example.com", submittedCredentials.getName());
        assertEquals("correct-password", submittedCredentials.getCredentials());
        order.verify(authService).loginUser("user@example.com");
    }

    @Test
    void loginRejectsAuthenticationFailureWithoutCallingAuthService() throws Exception {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("internal detail"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        verifyNoInteractions(authService);
    }

    @Test
    void loginRejectsMissingEmailInvalidEmailAndMissingPassword() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"password":"correct-password"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"not-an-email","password":"correct-password"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"user@example.com"}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authenticationManager, authService);
    }

    @Test
    void refreshReturnsRotatedTokens() throws Exception {
        when(authService.refreshAccessToken("old-refresh"))
                .thenReturn(new AuthResponse("access-token", "new-refresh"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old-refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"));

        verify(authService).refreshAccessToken("old-refresh");
    }

    @Test
    void refreshMapsInvalidRefreshTokenToUnauthorized() throws Exception {
        when(authService.refreshAccessToken("invalid"))
                .thenThrow(new InvalidRefreshTokenException("Invalid refresh token"));

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"invalid\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid refresh token"));
    }

    @Test
    void refreshRejectsBlankTokenWithoutCallingService() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\" \"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void resetPasswordReturnsSuccessAndDelegatesRequest() throws Exception {
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"reset-token","newPassword":"new-password-123",
                                 "confirmPassword":"new-password-123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Password reset successfully."));

        org.mockito.ArgumentCaptor<ResetPasswordRequest> requestCaptor =
                org.mockito.ArgumentCaptor.forClass(ResetPasswordRequest.class);
        verify(authService).resetPassword(requestCaptor.capture());
        assertEquals("reset-token", requestCaptor.getValue().getToken());
        assertEquals("new-password-123", requestCaptor.getValue().getNewPassword());
        assertEquals("new-password-123", requestCaptor.getValue().getConfirmPassword());
    }

    @Test
    void resetPasswordRejectsInvalidRequestBeforeCallingService() throws Exception {
        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newPassword":"new-password-123","confirmPassword":"new-password-123"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"reset-token","newPassword":"short","confirmPassword":"short"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"reset-token","newPassword":"new-password-123","confirmPassword":" "}
                                """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void resetPasswordMapsInvalidTokenToBadRequest() throws Exception {
        doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,
                "Invalid or expired password reset token"
        )).when(authService).resetPassword(any(ResetPasswordRequest.class));

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"invalid-token","newPassword":"new-password-123",
                                 "confirmPassword":"new-password-123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logoutUsesAuthenticatedEmailAndBearerToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .principal(new UsernamePasswordAuthenticationToken(
                                "user@example.com", "not-used"))
                        .header("Authorization", "Bearer access-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh-token\"}"))
                .andExpect(status().isOk());

        verify(authService).logoutUser("user@example.com", "access-token", "refresh-token");
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void updatePasswordDelegatesRequestForAuthenticatedUser() throws Exception {
        mockMvc.perform(post("/api/auth/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"current","newPassword":"new-password-123",
                                 "confirmNewPassword":"new-password-123"}
                                """))
                .andExpect(status().isOk());

        verify(authService).changePassword(
                eq("user@example.com"),
                any(ChangePasswordRequest.class)
        );
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void updatePasswordMapsIncorrectCurrentPasswordToBadRequest() throws Exception {
        doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,
                "Current password is incorrect"
        )).when(authService).changePassword(eq("user@example.com"), any(ChangePasswordRequest.class));

        mockMvc.perform(post("/api/auth/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"wrong","newPassword":"new-password-123",
                                 "confirmNewPassword":"new-password-123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifyPageReturnsHtmlWithoutCallingService() throws Exception {
        mockMvc.perform(get("/api/auth/verify"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Verify your email")));

        verifyNoInteractions(authService);
    }

    @Test
    void verifyPostDelegatesToken() throws Exception {
        mockMvc.perform(post("/api/auth/verify").param("token", "verification-token"))
                .andExpect(status().isOk())
                .andExpect(content().string("Email verified successfully. You can now login."));

        verify(authService).verifyEmail("verification-token");
    }

    @Test
    void verifyPostMapsInvalidOrExpiredTokenToBadRequest() throws Exception {
        doThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST,
                "Verification token expired"
        )).when(authService).verifyEmail("expired-token");

        mockMvc.perform(post("/api/auth/verify").param("token", "expired-token"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resendVerificationDelegatesEmailAndReturnsNonEnumeratingMessage() throws Exception {
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        "If the account requires verification, a new email will be sent."));

        verify(authService).resendVerificationEmail("user@example.com");
    }

    @Test
    void resendVerificationRejectsInvalidEmailWithoutCallingService() throws Exception {
        mockMvc.perform(post("/api/auth/resend-verification")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad-email\"}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(authService);
    }

    @Test
    void profileReturnsUserResponseForAuthenticatedUser() throws Exception {
        User user = new User();
        user.setId(12L);
        user.setName("Test User");
        user.setEmail("user@example.com");
        user.setRole(Role.USER);
        when(authService.getUserProfile("user@example.com")).thenReturn(user);

        mockMvc.perform(get("/api/auth/profile")
                        .principal(new UsernamePasswordAuthenticationToken(
                                "user@example.com", "not-used")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.name").value("Test User"))
                .andExpect(jsonPath("$.email").value("user@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));

        verify(authService).getUserProfile("user@example.com");
    }

    @Test
    void profileReturnsAdminRoleFromLoadedUser() throws Exception {
        User user = new User();
        user.setId(13L);
        user.setName("Admin User");
        user.setEmail("admin@example.com");
        user.setRole(Role.ADMIN);
        when(authService.getUserProfile("admin@example.com")).thenReturn(user);

        mockMvc.perform(get("/api/auth/profile")
                        .principal(new UsernamePasswordAuthenticationToken(
                                "admin@example.com", "not-used")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(13))
                .andExpect(jsonPath("$.name").value("Admin User"))
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"));

        verify(authService).getUserProfile("admin@example.com");
    }
}
