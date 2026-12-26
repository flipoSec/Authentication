package com.auth.authapi.controller;

import com.auth.authapi.dto.*;
import com.auth.authapi.entity.RefreshToken;
import com.auth.authapi.entity.User;
import com.auth.authapi.service.AuthService;
import com.auth.authapi.service.RefreshTokenService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    @Autowired
    private AuthService authSrvc;

    @Autowired
    private AuthenticationManager authenticationManager;

    @PostMapping("/register")
    public ResponseEntity<UserResponse> registerUser(@Valid @RequestBody RegisterRequest request){
        User user = new User();
        user.setName(request.getName());
        user.setEmail(request.getEmail());
        user.setPassword(request.getPassword());
        User registerdUSer = authSrvc.registerUser(user);
        UserResponse userR = new UserResponse(registerdUSer.getId(), registerdUSer.getName(), registerdUSer.getEmail());

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(userR);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> loginUser(@Valid @RequestBody LoginRequest request) throws Exception {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail(),
                        request.getPassword()
                )
        );
        AuthResponse authRes = authSrvc.loginUser(authentication.getName());

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(authRes);
    }

    @GetMapping("/profile")
    public ResponseEntity<ProfileResponse> userProfile(Authentication authentication){
        String email = authentication.getName();
        User user = authSrvc.getUserProfile(email);
        ProfileResponse userResponse = new ProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole()
        );
        return ResponseEntity.status(HttpStatus.OK)
                .body(userResponse);
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> createRefreshToken(@Valid @RequestBody RefreshRequest request) throws Exception {
        AuthResponse authRes = authSrvc.refreshAccessToken(
                request.getRefreshToken()
        );

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(authRes);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logoutUser(Authentication auth,
            @RequestHeader("Authorization") String authorizationHeader,
            @Valid @RequestBody LogoutRequest request) throws Exception {

        String accessToken = authorizationHeader.substring(7);
        authSrvc.logoutUser(
                auth.getName(),
                accessToken,
                request.getRefreshToken()
        );

        return ResponseEntity
                .status(HttpStatus.OK)
                .build();
    }

    @PostMapping("/update")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) throws Exception {

        String email = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        authSrvc.changePassword(email, request);

        return ResponseEntity
                .status(HttpStatus.OK)
                .build();
    }

    @GetMapping("/verify")
    public ResponseEntity<String> showVerificationPage(){

        String html = """
        <!DOCTYPE html>
        <html>
        <head>
            <title>Email Verification</title>
        </head>
        <body>
            <h2>Verify your email</h2>
            <p>Click the button below to activate your account.</p>

            <form method="POST" action="/api/auth/verify">
                <input type="hidden" id="token" name="token" value="">
                <button type="submit">Confirm Email</button>
            </form>
            <script>
                const token = new URLSearchParams(window.location.search).get("token");
                document.getElementById("token").value = token || "";
            </script>
        </body>
        </html>
        """;

        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    @PostMapping("/verify")
    public ResponseEntity<String> verifyEmail(@RequestParam String token) {

        authSrvc.verifyEmail(token);
        return ResponseEntity.ok(
                "Email verified successfully. You can now login."
        );
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<String> resendVerificationEmail(
            @Valid @RequestBody ResendVerificationRequest request) {

        authSrvc.resendVerificationEmail(request.getEmail());

        return ResponseEntity.ok(
                "If the account requires verification, a new email will be sent."
        );
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request) {

        authSrvc.forgotPassword(request.getEmail());

        return ResponseEntity.ok(
                Map.of(
                        "message",
                        "If an account exists with this email, a password reset link will be sent."
                )
        );
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request) {

        authSrvc.resetPassword(request);

        return ResponseEntity.ok(
                Map.of("message", "Password reset successfully.")
        );
    }

}
