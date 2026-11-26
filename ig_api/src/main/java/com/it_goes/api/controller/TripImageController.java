package com.it_goes.api.controller;

import com.it_goes.api.dto.GalleryPageDto;
import com.it_goes.api.dto.TripImageDto;
import com.it_goes.api.service.TripImageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class TripImageController {
    private final TripImageService images;

    public TripImageController(TripImageService images) { this.images = images; }

    public record IntentRequest(@NotBlank String filename, @NotBlank String contentType, @Positive long size) {}

    @PostMapping("images/upload-intents")
    public TripImageService.UploadIntent intent(Authentication auth, @Valid @RequestBody IntentRequest request) {
        return images.intent(auth.getName(), request.filename(), request.contentType(), request.size());
    }

    @PostMapping("images/{id}/complete")
    public TripImageDto complete(Authentication auth, @PathVariable long id) {
        return images.complete(auth.getName(), id);
    }

    @GetMapping("trips/{id}/images")
    public List<TripImageDto> list(@PathVariable long id) { return images.list(id); }

    @GetMapping("images")
    public GalleryPageDto gallery(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "24") int size,
            @RequestParam(required = false) Long locationId,
            @RequestParam(required = false) Long seasonId,
            @RequestParam(defaultValue = "newest") String sort) {
        return images.gallery(page, size, locationId, seasonId, sort);
    }
}
