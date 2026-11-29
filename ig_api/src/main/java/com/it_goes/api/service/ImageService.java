package com.it_goes.api.service;

public interface ImageService {
    /** Public image host (CloudFront), set from {@code images.base-url} at startup by {@code AwsConfig}. */
    final class Host {
        private static volatile String baseUrl;
        private Host() {}
    }

    static void setBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) throw new IllegalArgumentException("images.base-url must be set");
        Host.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    static String buildImageUrl(String key) {
        if (key == null || key.isBlank()) return null;
        String base = Host.baseUrl;
        if (base == null) throw new IllegalStateException("Image base URL not configured (images.base-url)");
        return String.format("%s/%s", base, key);
    }
}
