package com.it_goes.api.config.security;

import com.it_goes.api.service.ImageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.S3Client;

@Configuration
public class AwsConfig {
    private final Region region;

    // Region is the bucket's region (images.region); credentials still resolve from the default chain.
    public AwsConfig(@Value("${images.region}") String region,
                     @Value("${images.base-url}") String imageBaseUrl) {
        this.region = Region.of(region);
        ImageService.setBaseUrl(imageBaseUrl);
    }

    @Bean
    S3Presigner s3Presigner() {
        return S3Presigner.builder()
                .region(region)
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }

    @Bean
    S3Client s3Client() {
        return S3Client.builder()
                .region(region)
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }
}
