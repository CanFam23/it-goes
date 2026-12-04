package com.it_goes.api.controller;

import com.it_goes.api.config.security.SecurityConfig;
import com.it_goes.api.config.security.jwt.AuthEntryPointJwt;
import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsServiceImpl;
import com.it_goes.api.service.ProfileService;
import com.it_goes.api.util.enums.Social;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ProfileController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthEntryPointJwt.class})
class ProfilePathTests {
    private static final String LINKS = """
            {"links":[{"platform":"INSTAGRAM","handle":"alice.skis","url":"https://www.instagram.com/alice.skis"}]}""";

    @Autowired MockMvc mvc;
    @MockitoBean ProfileService service;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean JwtUtils jwtUtils;

    @Test
    void peopleArePublicButProfileReadsAndEditsNeedLogin() throws Exception {
        when(service.listPeople()).thenReturn(List.of(new ProfileService.Person("Nick", null,
                List.of(new ProfileService.Link(Social.INSTAGRAM, "nick.clouse", "https://www.instagram.com/nick.clouse")))));
        mvc.perform(get("/people"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Nick"))
                .andExpect(jsonPath("$[0].photoUrl").isEmpty())
                .andExpect(jsonPath("$[0].links[0].platform").value("INSTAGRAM"))
                .andExpect(jsonPath("$[0].links[0].handle").value("nick.clouse"));

        mvc.perform(get("/me/profile")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/me/profile").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(LINKS))
                .andExpect(status().isUnauthorized());
        verify(service, never()).getProfile(any());
        verify(service, never()).updateLinks(any(), any());
    }

    @Test
    @WithMockUser(username = "alice")
    void editsUseTheAuthenticatedNameAndRejectCrossSiteOrigins() throws Exception {
        final List<ProfileService.Link> links = List.of(
                new ProfileService.Link(Social.INSTAGRAM, "alice.skis", "https://www.instagram.com/alice.skis"));
        when(service.updateLinks("alice", links)).thenReturn(new ProfileService.Profile(true, null, links));

        mvc.perform(patch("/me/profile").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(LINKS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showOnAbout").value(true))
                .andExpect(jsonPath("$.links[0].url").value("https://www.instagram.com/alice.skis"));
        verify(service).updateLinks("alice", links);

        mvc.perform(patch("/me/profile").header("Origin", "https://other.example")
                .contentType("application/json").content(LINKS))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/me/profile").contentType("application/json").content(LINKS))
                .andExpect(status().isForbidden());
        verifyNoMoreInteractions(service);
    }

    @Test
    @WithMockUser(username = "alice")
    void invalidLinksReturnTheServiceMessageAndUnknownPlatformsAreRejected() throws Exception {
        when(service.updateLinks(eq("alice"), any())).thenThrow(new AccountRequestException(HttpStatus.BAD_REQUEST,
                "Enter your Instagram link, starting with https://instagram.com/."));
        mvc.perform(patch("/me/profile").header("Origin", "http://localhost:3000")
                .contentType("application/json").content(LINKS))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Enter your Instagram link, starting with https://instagram.com/."));

        mvc.perform(patch("/me/profile").header("Origin", "http://localhost:3000")
                .contentType("application/json")
                .content("{\"links\":[{\"platform\":\"MYSPACE\",\"handle\":\"a\",\"url\":\"https://myspace.com/a\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void settingAPhotoNeedsLoginAnAllowedOriginAndUsesTheAuthenticatedName() throws Exception {
        mvc.perform(put("/me/profile/photo").header("Origin", "http://localhost:3000")
                .contentType("application/json").content("{\"imageId\":8}"))
                .andExpect(status().isUnauthorized());
        verify(service, never()).setPhoto(any(), any());
    }

    @Test
    @WithMockUser(username = "alice")
    void settingAPhotoReturnsTheNewPhotoUrl() throws Exception {
        when(service.setPhoto("alice", 8L)).thenReturn(
                new ProfileService.Profile(true, "https://images.example.test/images/uploads/8.jpg", List.of()));

        mvc.perform(put("/me/profile/photo").header("Origin", "http://localhost:3000")
                .contentType("application/json").content("{\"imageId\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoUrl").value("https://images.example.test/images/uploads/8.jpg"));
        verify(service).setPhoto("alice", 8L);

        mvc.perform(put("/me/profile/photo").header("Origin", "https://other.example")
                .contentType("application/json").content("{\"imageId\":8}"))
                .andExpect(status().isForbidden());
        verifyNoMoreInteractions(service);
    }
}
