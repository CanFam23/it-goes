package com.it_goes.api.controller;

import com.it_goes.api.config.security.SecurityConfig;
import com.it_goes.api.config.security.jwt.AuthEntryPointJwt;
import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsServiceImpl;
import com.it_goes.api.service.TripService;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.GlobalExceptionHandler;
import com.it_goes.api.util.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.HttpStatus;

import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TripController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthEntryPointJwt.class})
class TripEditPathTests {
    @Autowired MockMvc mvc;
    @MockitoBean TripService trips;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean JwtUtils jwtUtils;

    private static final String BODY = """
            {"title":"Edited","dateOfTrip":"2025-01-10","locationId":2,"participantIds":[],
             "body":{"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"Hello","format":0}]}]}}}
            """;

    @Test
    void anonymousEditsAreRejected() throws Exception {
        mvc.perform(patch("/trips/7").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(BODY)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/trips/7").header("Origin", "http://localhost:3000"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "alice")
    void writesRequireAllowedOrigin() throws Exception {
        mvc.perform(patch("/trips/7").header("Origin", "https://other.example")
                .contentType("application/json").content(BODY)).andExpect(status().isForbidden());
        mvc.perform(delete("/trips/7")).andExpect(status().isForbidden());
        verifyNoInteractions(trips);
    }

    @Test
    @WithMockUser(username = "alice")
    void deleteUsesAuthenticatedAuthor() throws Exception {
        mvc.perform(delete("/trips/7").header("Origin", "http://localhost:3000"))
                .andExpect(status().isNoContent());
        verify(trips).deleteTrip("alice", 7L);
    }

    @Test
    @WithMockUser(username = "alice")
    void editUsesAuthenticatedAuthorAndReturnsAuthorizationErrors() throws Exception {
        mvc.perform(patch("/trips/7").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(BODY)).andExpect(status().isOk());
        verify(trips).updateTrip(eq("alice"), eq(7L), any());

        doThrow(new AccountRequestException(HttpStatus.FORBIDDEN, "Only the trip author can change this trip."))
                .when(trips).deleteTrip("alice", 7L);
        mvc.perform(delete("/trips/7").header("Origin", "http://localhost:3000"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "alice")
    void missingTripReturnsNotFound() throws Exception {
        doThrow(new NotFoundException("Trip not found.")).when(trips).deleteTrip("alice", 7L);
        mvc.perform(delete("/trips/7").header("Origin", "http://localhost:3000"))
                .andExpect(status().isNotFound());
    }
}
