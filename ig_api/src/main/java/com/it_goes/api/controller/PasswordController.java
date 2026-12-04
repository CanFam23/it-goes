package com.it_goes.api.controller;

import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.payload.response.MessageResponse;
import com.it_goes.api.service.AuthRateLimiter;
import com.it_goes.api.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Changing the signed-in user's password. */
@RestController
public class PasswordController {
    private static final Logger logger = LoggerFactory.getLogger(PasswordController.class);

    private final UserService users;
    private final JwtUtils jwtUtils;
    private final AuthRateLimiter rateLimiter;
    private final boolean secureCookie;

    public PasswordController(UserService users, JwtUtils jwtUtils, AuthRateLimiter rateLimiter,
                              @Value("${auth.cookie.secure:true}") boolean secureCookie) {
        this.users = users;
        this.jwtUtils = jwtUtils;
        this.rateLimiter = rateLimiter;
        this.secureCookie = secureCookie;
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword, String confirmPassword) {}

    /** Ends every other session, and sends a fresh sign-in cookie so this one stays signed in. */
    @PutMapping("/me/password")
    public ResponseEntity<MessageResponse> change(Authentication auth, @RequestBody ChangePasswordRequest request) {
        // Shares the sign-in limit, so a stolen session can't be used to guess the current password faster.
        final AuthRateLimiter.Decision limit = rateLimiter.tryConsumeSignin(auth.getName());
        if (!limit.allowed()) {
            logger.warn("Password change rate limit hit");
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(limit.retryAfterSeconds()))
                    .body(new MessageResponse("Too many attempts. Try again in " + limit.retryAfterSeconds() + " seconds."));
        }

        final User user = users.changePassword(auth.getName(),
                request.currentPassword(), request.newPassword(), request.confirmPassword());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, JwtUtils.authCookie(jwtUtils.generateJwtToken(user), secureCookie).toString())
                .body(new MessageResponse("Password changed. You've been signed out everywhere else."));
    }
}
