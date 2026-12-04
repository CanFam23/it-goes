package com.it_goes.api.controller;

import com.it_goes.api.service.ProfileService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ProfileController {
    private final ProfileService service;

    public ProfileController(ProfileService service) {
        this.service = service;
    }

    @GetMapping("/people")
    public List<ProfileService.Person> people() {
        return service.listPeople();
    }

    @GetMapping("/me/profile")
    public ProfileService.Profile profile(Authentication auth) {
        return service.getProfile(auth.getName());
    }

    @PatchMapping("/me/profile")
    public ProfileService.Profile update(Authentication auth, @RequestBody ProfileRequest request) {
        return service.updateLinks(auth.getName(), request.links());
    }

    @PutMapping("/me/profile/photo")
    public ProfileService.Profile setPhoto(Authentication auth, @RequestBody PhotoRequest request) {
        return service.setPhoto(auth.getName(), request.imageId());
    }

    public record ProfileRequest(List<ProfileService.Link> links) {}
    public record PhotoRequest(Long imageId) {}
}
