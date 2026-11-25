package com.it_goes.api.service;

public interface ImageService {
    String BASE_URL = "https://d1dzvxab0ym7or.cloudfront.net";

    static String buildImageUrl(String key) {
        if (key == null || key.isBlank()) return null;
        return String.format("%s/%s", BASE_URL, key);
    }
}
