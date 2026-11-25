package com.it_goes.api.controller;

import com.it_goes.api.config.security.SecurityConfig;
import com.it_goes.api.config.security.jwt.AuthEntryPointJwt;
import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsServiceImpl;
import com.it_goes.api.service.TripImageService;
import com.it_goes.api.util.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TripImageController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthEntryPointJwt.class})
class TripImagePathTests {
    @Autowired MockMvc mvc;
    @MockitoBean TripImageService images;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean JwtUtils jwtUtils;

    private static final String REQUEST = "{\"filename\":\"snow.jpg\",\"contentType\":\"image/jpeg\",\"size\":5}";

    @Test
    void anonymousCanListButCannotUpload() throws Exception {
        when(images.list(7L)).thenReturn(List.of());
        mvc.perform(get("/trips/7/images")).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(post("/images/upload-intents").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(REQUEST)).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "alice")
    void uploadIntentRequiresOriginAndUsesAuthenticatedUser() throws Exception {
        mvc.perform(post("/images/upload-intents").header("Origin", "https://other.example")
                .contentType("application/json").content(REQUEST)).andExpect(status().isForbidden());
        when(images.intent("alice", "snow.jpg", "image/jpeg", 5L))
                .thenReturn(new TripImageService.UploadIntent(11L, "https://s3.example/upload", "image/jpeg"));
        mvc.perform(post("/images/upload-intents").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(REQUEST)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(11));
        verify(images).intent("alice", "snow.jpg", "image/jpeg", 5L);
    }
}
