package com.it_goes.api.controller;

import com.it_goes.api.config.security.SecurityConfig;
import com.it_goes.api.config.security.jwt.AuthEntryPointJwt;
import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsServiceImpl;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.service.AuthRateLimiter;
import com.it_goes.api.service.UserService;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PasswordController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthEntryPointJwt.class, AuthRateLimiter.class})
class PasswordPathTests {
    private static final String BODY = """
            {"currentPassword":"Old-pass1!","newPassword":"New-pass2!","confirmPassword":"New-pass2!"}""";

    @Autowired MockMvc mvc;
    @MockitoBean UserService users;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean JwtUtils jwtUtils;

    @Test
    void changingAPasswordNeedsLogin() throws Exception {
        mvc.perform(put("/me/password").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(BODY))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(users);
    }

    @Test
    @WithMockUser(username = "alice")
    void aChangeUsesTheAuthenticatedNameAndSendsAFreshCookie() throws Exception {
        final User alice = new User("alice", "alice@example.com", "new-hash", "Alice", "Skier", null);
        when(users.changePassword("alice", "Old-pass1!", "New-pass2!", "New-pass2!")).thenReturn(alice);
        when(jwtUtils.generateJwtToken(alice)).thenReturn("fresh-token");

        mvc.perform(put("/me/password").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(BODY))
                .andExpect(status().isOk())
                .andExpect(header().string("Set-Cookie", containsString("token=fresh-token")))
                .andExpect(header().string("Set-Cookie", containsString("HttpOnly")))
                .andExpect(jsonPath("$.message").value(containsString("Password changed")));

        mvc.perform(put("/me/password").header("Origin", "https://other.example")
                .contentType("application/json").content(BODY))
                .andExpect(status().isForbidden());
        verify(users, times(1)).changePassword(any(), any(), any(), any());
    }

    @Test
    @WithMockUser(username = "bob")
    void aWrongCurrentPasswordReturnsTheMessageAndRepeatedTriesAreLimited() throws Exception {
        when(users.changePassword(any(), any(), any(), any()))
                .thenThrow(new AccountRequestException(HttpStatus.BAD_REQUEST, "Your current password is incorrect."));

        for (int i = 0; i < 5; i++) {
            mvc.perform(put("/me/password").header("Origin", "http://localhost:3000")
                    .contentType("application/json").content(BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Your current password is incorrect."))
                    .andExpect(header().doesNotExist("Set-Cookie"));
        }
        mvc.perform(put("/me/password").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(BODY))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
