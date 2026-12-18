package com.auth.authapi.service;

import com.auth.authapi.dto.AuthResponse;
import com.auth.authapi.dto.ChangePasswordRequest;
import com.auth.authapi.dto.ResetPasswordRequest;
import com.auth.authapi.entity.PasswordResetToken;
import com.auth.authapi.entity.RefreshToken;
import com.auth.authapi.entity.User;
import com.auth.authapi.entity.VerificationToken;
import com.auth.authapi.exception.EmailAlreadyExistsException;
import com.auth.authapi.exception.InvalidRefreshTokenException;
import com.auth.authapi.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String APP_BASE_URL = "https://auth.example.com";

    @Mock
    private UserRepository userRepo;

    @Mock
    private RateLimitService rateLimitService;

    @Mock
    private PasswordResetTokenService passwordResetTokenService;

    @Mock
    private VerificationTokenService verificationTokenService;

    @Mock
    private EmailService emailService;

    @Mock
    private JWTService jwtSrvc;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private PasswordEncoder passEncoder;

    @Mock
    private RedisService redisSrvc;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "appBaseUrl", APP_BASE_URL);
    }

    @Test
    void resendVerificationEmailDoesNothingWhenUserDoesNotExist() {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.empty());

        authService.resendVerificationEmail(EMAIL);

        verify(userRepo).findByEmail(EMAIL);
        verifyNoInteractions(rateLimitService, verificationTokenService, emailService);
    }

    @Test
    void resendVerificationEmailDoesNothingWhenUserIsAlreadyEnabled() {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user(true)));

        authService.resendVerificationEmail(EMAIL);

        verify(userRepo).findByEmail(EMAIL);
        verifyNoInteractions(rateLimitService, verificationTokenService, emailService);
    }

    @Test
    void resendVerificationEmailDoesNothingWhenRateLimitDeniesRequest() {
        User user = user(false);
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(rateLimitService.isEmailAllowed(EMAIL)).thenReturn(false);

        authService.resendVerificationEmail(EMAIL);

        verify(rateLimitService).isEmailAllowed(EMAIL);
        verifyNoInteractions(verificationTokenService, emailService);
    }

    @Test
    void resendVerificationEmailInvalidatesPreviousTokensAndSendsNewTokenWhenAllowed() throws Exception {
        User user = user(false);
        String rawToken = "new-verification-token";
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(rateLimitService.isEmailAllowed(EMAIL)).thenReturn(true);
        when(verificationTokenService.createVerificationToken(user)).thenReturn(rawToken);

        authService.resendVerificationEmail(EMAIL);

        InOrder inOrder = inOrder(verificationTokenService, emailService);
        inOrder.verify(verificationTokenService).invalidatePreviousTokens(user);
        inOrder.verify(verificationTokenService).createVerificationToken(user);
        inOrder.verify(emailService).sendVerificationEmail(
                EMAIL,
                APP_BASE_URL + "/api/auth/verify?token=" + rawToken
        );
    }

    @Test
    void resendVerificationEmailWrapsEmailFailure() throws Exception {
        User user = user(false);
        String rawToken = "new-verification-token";
        String url = APP_BASE_URL + "/api/auth/verify?token=" + rawToken;
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(rateLimitService.isEmailAllowed(EMAIL)).thenReturn(true);
        when(verificationTokenService.createVerificationToken(user)).thenReturn(rawToken);
        org.mockito.Mockito.doThrow(new jakarta.mail.MessagingException("mail failed"))
                .when(emailService).sendVerificationEmail(EMAIL, url);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> authService.resendVerificationEmail(EMAIL)
        );

        assertEquals("Failed to resend verification email", exception.getMessage());
        assertTrue(exception.getCause() instanceof jakarta.mail.MessagingException);
    }

    @Test
    void verifyEmailEnablesAndSavesUserAndMarksTokenAsUsed() {
        String rawToken = "valid-verification-token";
        User user = user(false);
        VerificationToken token = new VerificationToken();
        token.setUser(user);
        when(verificationTokenService.validateVerificationToken(rawToken)).thenReturn(token);

        authService.verifyEmail(rawToken);

        assertTrue(user.isEnabled());
        verify(userRepo).save(user);
        verify(verificationTokenService).markTokenAsUsed(token);
    }

    @Test
    void verifyEmailPropagatesValidationFailureWithoutEnablingOrSavingUser() {
        String rawToken = "invalid-verification-token";
        User user = user(false);
        VerificationToken token = new VerificationToken();
        token.setUser(user);
        ResponseStatusException validationFailure = new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid verification token"
        );
        when(verificationTokenService.validateVerificationToken(rawToken))
                .thenThrow(validationFailure);

        ResponseStatusException thrown = assertThrows(
                ResponseStatusException.class,
                () -> authService.verifyEmail(rawToken)
        );

        assertSame(validationFailure, thrown);
        assertEquals(HttpStatus.BAD_REQUEST, thrown.getStatusCode());
        assertFalse(user.isEnabled());
        verify(userRepo, never()).save(user);
        verify(verificationTokenService, never()).markTokenAsUsed(token);
    }

    @Test
    void getUserProfileReturnsUserFoundByEmail() {
        User user = user(true);
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));

        User result = authService.getUserProfile(EMAIL);

        assertSame(user, result);
        verify(userRepo).findByEmail(EMAIL);
    }

    @Test
    void getUserProfileThrowsWhenUserDoesNotExist() {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(
                UsernameNotFoundException.class,
                () -> authService.getUserProfile(EMAIL)
        );

        assertEquals("User Not Found", exception.getMessage());
        verify(userRepo).findByEmail(EMAIL);
    }

    @Test
    void loginUserReturnsTokensForExistingUser() throws Exception {
        User user = user(true);
        user.setTokenVersion(3);
        String accessToken = "access-token";
        String refreshToken = "refresh-token";
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(jwtSrvc.generateToken(EMAIL, user.getTokenVersion())).thenReturn(accessToken);
        when(refreshTokenService.generateRefreshToken(user)).thenReturn(refreshToken);

        AuthResponse result = authService.loginUser(EMAIL);

        assertEquals(accessToken, result.getToken());
        assertEquals(refreshToken, result.getRefreshToken());
        verify(userRepo).findByEmail(EMAIL);
        verify(jwtSrvc).generateToken(EMAIL, user.getTokenVersion());
        verify(refreshTokenService).generateRefreshToken(user);
    }

    @Test
    void loginUserThrowsWhenUserDoesNotExist() {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(
                UsernameNotFoundException.class,
                () -> authService.loginUser(EMAIL)
        );

        assertEquals("User Not Found", exception.getMessage());
        verify(userRepo).findByEmail(EMAIL);
        verifyNoInteractions(jwtSrvc, refreshTokenService);
    }

    @Test
    void changePasswordThrowsWhenUserDoesNotExist() {
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.empty());

        UsernameNotFoundException exception = assertThrows(
                UsernameNotFoundException.class,
                () -> authService.changePassword(EMAIL, passwordChangeRequest())
        );

        assertEquals("User Not Found", exception.getMessage());
        verify(userRepo).findByEmail(EMAIL);
        verify(userRepo, never()).save(any(User.class));
        verify(refreshTokenService, never()).revokeAllUserTokens(any(User.class));
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPassword() {
        User user = user(true);
        user.setPassword("stored-password-hash");
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passEncoder.matches("current-password", "stored-password-hash")).thenReturn(false);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.changePassword(EMAIL, passwordChangeRequest())
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("Current password is incorrect", exception.getReason());
        assertEquals("stored-password-hash", user.getPassword());
        assertEquals(0, user.getTokenVersion());
        verify(userRepo, never()).save(any(User.class));
        verify(refreshTokenService, never()).revokeAllUserTokens(any(User.class));
    }

    @Test
    void changePasswordRejectsNewPasswordConfirmationMismatch() {
        User user = user(true);
        user.setPassword("stored-password-hash");
        ChangePasswordRequest request = new ChangePasswordRequest(
                "current-password",
                "new-password-123",
                "different-password-456"
        );
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passEncoder.matches("current-password", "stored-password-hash")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.changePassword(EMAIL, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("New password confirmation does not match", exception.getReason());
        assertEquals("stored-password-hash", user.getPassword());
        assertEquals(0, user.getTokenVersion());
        verify(userRepo, never()).save(any(User.class));
        verify(refreshTokenService, never()).revokeAllUserTokens(any(User.class));
    }

    @Test
    void changePasswordRejectsNewPasswordThatMatchesCurrentPassword() {
        User user = user(true);
        user.setPassword("stored-password-hash");
        ChangePasswordRequest request = new ChangePasswordRequest(
                "current-password",
                "new-password-123",
                "new-password-123"
        );
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passEncoder.matches("current-password", "stored-password-hash")).thenReturn(true);
        when(passEncoder.matches("new-password-123", "stored-password-hash")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.changePassword(EMAIL, request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("New password must be different from current password", exception.getReason());
        assertEquals("stored-password-hash", user.getPassword());
        assertEquals(0, user.getTokenVersion());
        verify(userRepo, never()).save(any(User.class));
        verify(refreshTokenService, never()).revokeAllUserTokens(any(User.class));
    }

    @Test
    void changePasswordEncodesNewPasswordIncrementsTokenVersionAndRevokesRefreshTokens() throws Exception {
        User user = user(true);
        user.setPassword("stored-password-hash");
        user.setTokenVersion(4);
        ChangePasswordRequest request = passwordChangeRequest();
        String encodedPassword = "new-password-hash";
        when(userRepo.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(passEncoder.matches("current-password", "stored-password-hash")).thenReturn(true);
        when(passEncoder.matches("new-password-123", "stored-password-hash")).thenReturn(false);
        when(passEncoder.encode("new-password-123")).thenReturn(encodedPassword);

        authService.changePassword(EMAIL, request);

        assertEquals(encodedPassword, user.getPassword());
        assertEquals(5, user.getTokenVersion());
        verify(passEncoder).encode("new-password-123");
        verify(userRepo).save(user);
        verify(refreshTokenService).revokeAllUserTokens(user);
    }

    @Test
    void registerUserSavesUserCreatesTokenAndSendsVerificationEmail() throws Exception {
        User user = user(true);
        user.setPassword("plain-password");
        String encodedPassword = "encoded-password";
        String rawToken = "verification-token";
        when(userRepo.existsByEmail(EMAIL)).thenReturn(false);
        when(passEncoder.encode("plain-password")).thenReturn(encodedPassword);
        when(userRepo.save(user)).thenReturn(user);
        when(verificationTokenService.createVerificationToken(user)).thenReturn(rawToken);

        User result = authService.registerUser(user);

        assertSame(user, result);
        assertEquals(encodedPassword, user.getPassword());
        assertEquals(com.auth.authapi.enums.Role.USER, user.getRole());
        assertFalse(user.isEnabled());
        InOrder inOrder = inOrder(userRepo, verificationTokenService, emailService);
        inOrder.verify(userRepo).save(user);
        inOrder.verify(verificationTokenService).createVerificationToken(user);
        inOrder.verify(emailService).sendVerificationEmail(
                EMAIL,
                APP_BASE_URL + "/api/auth/verify?token=" + rawToken
        );
    }

    @Test
    void registerUserRejectsExistingEmailWithoutSavingOrSendingEmail() {
        User user = user(true);
        when(userRepo.existsByEmail(EMAIL)).thenReturn(true);

        assertThrows(EmailAlreadyExistsException.class, () -> authService.registerUser(user));

        verify(userRepo, never()).save(any(User.class));
        verifyNoInteractions(passEncoder, verificationTokenService, emailService);
    }

    @Test
    void registerUserWrapsVerificationEmailFailure() throws Exception {
        User user = user(true);
        user.setPassword("plain-password");
        String rawToken = "verification-token";
        when(userRepo.existsByEmail(EMAIL)).thenReturn(false);
        when(passEncoder.encode("plain-password")).thenReturn("encoded-password");
        when(userRepo.save(user)).thenReturn(user);
        when(verificationTokenService.createVerificationToken(user)).thenReturn(rawToken);
        org.mockito.Mockito.doThrow(new jakarta.mail.MessagingException("mail failed"))
                .when(emailService).sendVerificationEmail(
                        EMAIL,
                        APP_BASE_URL + "/api/auth/verify?token=" + rawToken
                );

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> authService.registerUser(user)
        );

        assertEquals("Failed to send verification email", exception.getMessage());
        assertTrue(exception.getCause() instanceof jakarta.mail.MessagingException);
        verify(userRepo).save(user);
    }

    @Test
    void refreshAccessTokenRevokesOldTokenThenReturnsNewTokens() throws Exception {
        String oldRawToken = "old-refresh-token";
        User user = user(true);
        user.setTokenVersion(7);
        RefreshToken oldToken = new RefreshToken();
        oldToken.setUser(user);
        String newRefreshToken = "new-refresh-token";
        String newAccessToken = "new-access-token";
        when(refreshTokenService.validateRefreshTokenWithLock(oldRawToken)).thenReturn(oldToken);
        when(refreshTokenService.generateRefreshToken(user)).thenReturn(newRefreshToken);
        when(jwtSrvc.generateToken(EMAIL, 7)).thenReturn(newAccessToken);

        AuthResponse response = authService.refreshAccessToken(oldRawToken);

        assertEquals(newAccessToken, response.getToken());
        assertEquals(newRefreshToken, response.getRefreshToken());
        InOrder inOrder = inOrder(refreshTokenService, jwtSrvc);
        inOrder.verify(refreshTokenService).validateRefreshTokenWithLock(oldRawToken);
        inOrder.verify(refreshTokenService).revokeToken(oldToken);
        inOrder.verify(refreshTokenService).generateRefreshToken(user);
        inOrder.verify(jwtSrvc).generateToken(EMAIL, 7);
    }

    @Test
    void refreshAccessTokenDoesNotRotateTokensWhenValidationFails() throws Exception {
        String rawToken = "invalid-refresh-token";
        Exception validationFailure = new Exception("invalid refresh token");
        when(refreshTokenService.validateRefreshTokenWithLock(rawToken)).thenThrow(validationFailure);

        Exception thrown = assertThrows(Exception.class, () -> authService.refreshAccessToken(rawToken));

        assertSame(validationFailure, thrown);
        verify(refreshTokenService, never()).revokeToken(any(RefreshToken.class));
        verify(refreshTokenService, never()).generateRefreshToken(any(User.class));
        verifyNoInteractions(jwtSrvc);
    }

    @Test
    void logoutUserRevokesRefreshAndAccessTokensForMatchingUser() throws Exception {
        String accessToken = "access-token";
        String rawRefreshToken = "refresh-token";
        String jti = "jwt-id";
        java.util.Date expiration = new java.util.Date();
        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setUser(user(true));
        when(refreshTokenService.validateRefreshToken(rawRefreshToken)).thenReturn(refreshToken);
        when(jwtSrvc.extractJti(accessToken)).thenReturn(jti);
        when(jwtSrvc.extractExpiration(accessToken)).thenReturn(expiration);

        authService.logoutUser(EMAIL, accessToken, rawRefreshToken);

        InOrder inOrder = inOrder(jwtSrvc, refreshTokenService, redisSrvc);
        inOrder.verify(refreshTokenService).validateRefreshToken(rawRefreshToken);
        inOrder.verify(jwtSrvc).extractJti(accessToken);
        inOrder.verify(jwtSrvc).extractExpiration(accessToken);
        inOrder.verify(refreshTokenService).revokeToken(refreshToken);
        inOrder.verify(redisSrvc).revokeToken(jti, expiration);
    }

    @Test
    void logoutUserRejectsRefreshTokenOwnedByAnotherUserWithoutRevokingTokens() throws Exception {
        String accessToken = "access-token";
        String rawRefreshToken = "refresh-token";
        RefreshToken refreshToken = new RefreshToken();
        User anotherUser = user(true);
        anotherUser.setEmail("another@example.com");
        refreshToken.setUser(anotherUser);
        when(refreshTokenService.validateRefreshToken(rawRefreshToken)).thenReturn(refreshToken);

        InvalidRefreshTokenException exception = assertThrows(
                InvalidRefreshTokenException.class,
                () -> authService.logoutUser(EMAIL, accessToken, rawRefreshToken)
        );

        assertEquals("Invalid refresh token", exception.getMessage());
        verify(refreshTokenService, never()).revokeToken(refreshToken);
        verifyNoInteractions(jwtSrvc, redisSrvc);
    }

    @Test
    void logoutUserPropagatesRefreshTokenValidationFailureWithoutRevokingAccessToken() throws Exception {
        String rawRefreshToken = "invalid-refresh-token";
        InvalidRefreshTokenException validationFailure =
                new InvalidRefreshTokenException("Invalid refresh token");
        when(refreshTokenService.validateRefreshToken(rawRefreshToken)).thenThrow(validationFailure);

        InvalidRefreshTokenException thrown = assertThrows(
                InvalidRefreshTokenException.class,
                () -> authService.logoutUser(EMAIL, "access-token", rawRefreshToken)
        );

        assertSame(validationFailure, thrown);
        verify(refreshTokenService, never()).revokeToken(any(RefreshToken.class));
        verifyNoInteractions(jwtSrvc, redisSrvc);
    }

    @Test
    void resetPasswordUpdatesPasswordVersionRevokesRefreshTokensAndConsumesToken() {
        User user = user(true);
        user.setTokenVersion(6);
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUser(user);
        ResetPasswordRequest request =
                new ResetPasswordRequest("raw-reset-token", "new-password-123", "new-password-123");
        when(passwordResetTokenService.validatePasswordResetTokenWithLock("raw-reset-token"))
                .thenReturn(resetToken);
        when(passEncoder.encode("new-password-123")).thenReturn("encoded-new-password");

        authService.resetPassword(request);

        assertEquals("encoded-new-password", user.getPassword());
        assertEquals(7, user.getTokenVersion());
        InOrder inOrder = inOrder(
                passwordResetTokenService,
                passEncoder,
                userRepo,
                refreshTokenService
        );
        inOrder.verify(passwordResetTokenService)
                .validatePasswordResetTokenWithLock("raw-reset-token");
        inOrder.verify(passEncoder).encode("new-password-123");
        inOrder.verify(userRepo).save(user);
        inOrder.verify(refreshTokenService).revokeAllUserTokens(user);
        inOrder.verify(passwordResetTokenService).markTokenAsUsed(resetToken);
    }

    @Test
    void resetPasswordRejectsConfirmationMismatchBeforeValidatingToken() {
        ResetPasswordRequest request =
                new ResetPasswordRequest("raw-reset-token", "new-password-123", "different-password");

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.resetPassword(request)
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        assertEquals("New password confirmation does not match", exception.getReason());
        verifyNoInteractions(passwordResetTokenService, passEncoder, userRepo, refreshTokenService);
    }

    @Test
    void resetPasswordDoesNotChangeUserWhenTokenValidationFails() {
        ResetPasswordRequest request =
                new ResetPasswordRequest("invalid-reset-token", "new-password-123", "new-password-123");
        ResponseStatusException validationFailure = new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid or expired password reset token"
        );
        when(passwordResetTokenService.validatePasswordResetTokenWithLock("invalid-reset-token"))
                .thenThrow(validationFailure);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.resetPassword(request)
        );

        assertSame(validationFailure, exception);
        verifyNoInteractions(passEncoder, userRepo, refreshTokenService);
        verify(passwordResetTokenService, never()).markTokenAsUsed(any(PasswordResetToken.class));
    }

    private ChangePasswordRequest passwordChangeRequest() {
        return new ChangePasswordRequest(
                "current-password",
                "new-password-123",
                "new-password-123"
        );
    }

    private User user(boolean enabled) {
        User user = new User();
        user.setEmail(EMAIL);
        user.setEnabled(enabled);
        return user;
    }
}
