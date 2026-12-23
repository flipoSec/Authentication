package com.auth.authapi.service;

import com.auth.authapi.entity.PasswordResetToken;
import com.auth.authapi.entity.User;
import com.auth.authapi.repository.PasswordResetTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Optional;

@Service
public class PasswordResetTokenService {

    @Autowired
    private PasswordResetTokenRepository tokenRepo;

    private final SecureRandom secureRandom = new SecureRandom();

    public String createPasswordResetToken(User user) {

        // Generate random token
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String rawToken = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        // Hash the token
        String tokenHash = hashToken(rawToken);

        // Set expiration to 15 minutes
        Date expiryDate = Date.from(
                Instant.now().plus(15, ChronoUnit.MINUTES)
        );

        // Create token entity
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setTokenHash(tokenHash);
        resetToken.setExpiryDate(expiryDate);
        resetToken.setUsed(false);
        resetToken.setUser(user);

        // Save token in database
        tokenRepo.save(resetToken);

        // Return raw token for the email link
        return rawToken;
    }

    public void invalidatePreviousTokens(User user) {

        List<PasswordResetToken> tokens = tokenRepo.findByUser(user);

        for (PasswordResetToken token : tokens) {
            token.setUsed(true);
        }

        tokenRepo.saveAll(tokens);
    }

    public PasswordResetToken validatePasswordResetTokenWithLock(String rawToken) {
        String tokenHash = hashToken(rawToken);
        Optional<PasswordResetToken> optionalToken =
                tokenRepo.findByTokenHashWithLock(tokenHash);

        if (optionalToken.isEmpty()) {
            throw invalidToken();
        }

        PasswordResetToken resetToken = optionalToken.get();
        if (resetToken.isUsed() || resetToken.getExpiryDate().before(new Date())) {
            throw invalidToken();
        }

        return resetToken;
    }

    public void markTokenAsUsed(PasswordResetToken resetToken) {
        resetToken.setUsed(true);
        tokenRepo.save(resetToken);
    }

    private String hashToken(String token) {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    token.getBytes(StandardCharsets.UTF_8)
            );

            return Base64.getEncoder().encodeToString(hashBytes);

        } catch (Exception e) {
            throw new IllegalStateException(
                    "Could not hash password reset token", e
            );
        }
    }

    private ResponseStatusException invalidToken() {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid or expired password reset token"
        );
    }
}