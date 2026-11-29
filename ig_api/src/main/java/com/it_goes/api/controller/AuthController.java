package com.it_goes.api.controller;

import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsImpl;
import com.it_goes.api.dto.UserDto;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.payload.request.LoginRequest;
import com.it_goes.api.payload.request.SignupRequest;
import com.it_goes.api.payload.response.UserDataResponse;
import com.it_goes.api.payload.response.MessageResponse;
import com.it_goes.api.service.AuthRateLimiter;
import com.it_goes.api.service.UserService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import com.it_goes.api.config.logging.RequestLoggingFilter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final Logger logger = LoggerFactory.getLogger(this.getClass().getName());

    @Autowired
    AuthenticationManager authenticationManager;

    @Autowired
    UserService userService;

    @Autowired
    JwtUtils jwtUtils;

    @Autowired
    AuthRateLimiter authRateLimiter;

    /** Secure by default; set auth.cookie.secure=false only for local HTTP dev. */
    @Value("${auth.cookie.secure:true}")
    boolean secureCookie;

    @PostMapping("/signin")
    public ResponseEntity<?> authenticateUser(@Valid @RequestBody LoginRequest loginRequest) {
        final AuthRateLimiter.Decision limit = authRateLimiter.tryConsumeSignin(loginRequest.getUsername());
        if (!limit.allowed()) {
            // No username in logs; the request ID ties this line to the request.
            logger.warn("Sign-in rate limit hit");
            return tooManyRequests(limit);
        }

        try {
            final Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            loginRequest.getUsername(),
                            loginRequest.getPassword()));

            SecurityContextHolder.getContext().setAuthentication(authentication);
            final String jwt = jwtUtils.generateJwtToken(authentication);

            if (jwt == null || jwt.isEmpty()) {
                logger.error("JWT generation returned null or empty token");
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("Authentication token generation failed");
            }

            final UserDetailsImpl userDetails = (UserDetailsImpl) authentication.getPrincipal();

            if (userDetails == null || userDetails.getUser() == null) {
                logger.error("UserDetails or User is null");
                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                        .body("User details not found");
            }

            MDC.put(RequestLoggingFilter.USER_ID, String.valueOf(userDetails.getUser().getId()));
            logger.info("Signed in user #{}", userDetails.getUser().getId());

            final ResponseCookie cookie = ResponseCookie.from("token", jwt)
                    .httpOnly(true)
                    .secure(secureCookie)
                    .sameSite("Lax")
                    .path("/")
                    .maxAge(86400)
                    .build();

            return ResponseEntity
                    .ok()
                    .header(HttpHeaders.SET_COOKIE, cookie.toString())
                    .body(new UserDataResponse(
                            userDetails.getUser().getUsername(),
                            userDetails.getUser().getEmail(),
                            userDetails.getUser().getFirstName(),
                            userDetails.getUser().getLastName()
                    ));

        } catch (BadCredentialsException e) {
            logger.info("Sign-in failed: bad credentials");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Invalid username / password"));
        }
    }

    @PostMapping("/signup")
    public ResponseEntity<?> registerUser(@Valid @RequestBody SignupRequest signUpRequest) {
        final AuthRateLimiter.Decision limit = authRateLimiter.tryConsumeSignup(signUpRequest.getEmail());
        if (!limit.allowed()) {
            logger.warn("Sign-up rate limit hit");
            return tooManyRequests(limit);
        }

        if (!signUpRequest.getPassword().equals(signUpRequest.getConfirmPassword())) {
            logger.debug("registerUser: Passwords do not match");
            return ResponseEntity.badRequest().body(new MessageResponse("Passwords do not match."));
        }

        final User newUser = userService.createUserWithAccessCode(new UserDto(
                signUpRequest.getUsername(),
                signUpRequest.getEmail(),
                signUpRequest.getPassword(),
                signUpRequest.getFirstName(),
                signUpRequest.getLastName(),
                null // TODO Need to handle saving images, prob in service
        ), signUpRequest.getAccessCode()).orElse(null);

        if (newUser == null) {
            logger.error("registerUser: Failed to create user");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new MessageResponse("Could not create your account. Please try again."));
        }

        logger.info("registerUser: Created new user with id #{}", newUser.getId());

        return ResponseEntity.ok(new MessageResponse("User registered successfully!"));
    }

    private static ResponseEntity<MessageResponse> tooManyRequests(AuthRateLimiter.Decision limit) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(limit.retryAfterSeconds()))
                .body(new MessageResponse("Too many attempts. Try again in " + limit.retryAfterSeconds() + " seconds."));
    }

    @GetMapping("/protected")
    public ResponseEntity<?> protectedEndpoint(@AuthenticationPrincipal UserDetailsImpl userDetails) {
        if (userDetails != null) {
            final User foundUser = userDetails.getUser();
            return ResponseEntity.ok(new UserDataResponse(
                    foundUser.getUsername(),
                    foundUser.getEmail(),
                    foundUser.getFirstName(),
                    foundUser.getLastName()
            ));
        }else{
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

}
