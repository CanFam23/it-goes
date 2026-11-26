package com.it_goes.api.controller;

import com.it_goes.api.config.security.SecurityConfig;
import com.it_goes.api.config.security.jwt.AuthEntryPointJwt;
import com.it_goes.api.config.security.jwt.JwtUtils;
import com.it_goes.api.config.security.user.UserDetailsServiceImpl;
import com.it_goes.api.dto.GalleryPageDto;
import com.it_goes.api.service.TripImageService;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TripImageController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthEntryPointJwt.class})
class GalleryPathTests {
    @Autowired MockMvc mvc;
    @MockitoBean TripImageService images;
    @MockitoBean UserDetailsServiceImpl userDetailsService;
    @MockitoBean JwtUtils jwtUtils;

    @Test
    void anonymousGalleryReturns200() throws Exception {
        when(images.gallery(0, 24, null, null, "newest"))
                .thenReturn(new GalleryPageDto(List.of(), 0));
        mvc.perform(get("/images")).andExpect(status().isOk());
    }

    @Test
    void badPageSizeReturns400() throws Exception {
        when(images.gallery(0, 0, null, null, "newest"))
                .thenThrow(new AccountRequestException(HttpStatus.BAD_REQUEST, "Invalid page or size."));
        mvc.perform(get("/images").param("size", "0")).andExpect(status().isBadRequest());
    }

    @Test
    void locationIdParamReachesService() throws Exception {
        when(images.gallery(0, 24, 5L, null, "newest"))
                .thenReturn(new GalleryPageDto(List.of(), 1));
        mvc.perform(get("/images").param("locationId", "5"))
                .andExpect(status().isOk());
        verify(images).gallery(0, 24, 5L, null, "newest");
    }

    @Test
    void sortOldestParamReachesService() throws Exception {
        when(images.gallery(0, 24, null, null, "oldest"))
                .thenReturn(new GalleryPageDto(List.of(), 1));
        mvc.perform(get("/images").param("sort", "oldest"))
                .andExpect(status().isOk());
        verify(images).gallery(0, 24, null, null, "oldest");
    }
}
