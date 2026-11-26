package com.it_goes.api.dto;

import java.time.LocalDate;

public record GalleryImageDto(Long id, String url, String caption,
                               Long tripId, String tripTitle, LocalDate tripDate) {}
