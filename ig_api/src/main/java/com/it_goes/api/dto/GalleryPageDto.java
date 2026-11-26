package com.it_goes.api.dto;

import java.util.List;

public record GalleryPageDto(List<GalleryImageDto> images, int numPages) {}
