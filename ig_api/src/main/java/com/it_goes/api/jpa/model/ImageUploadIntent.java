package com.it_goes.api.jpa.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Entity
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
@Table(name = "image_upload_intent")
public class ImageUploadIntent {
    public ImageUploadIntent(String s3Key, String imageName, User owner, String contentType, long byteSize) {
        this.s3Key = s3Key;
        this.imageName = imageName;
        this.owner = owner;
        this.contentType = contentType;
        this.byteSize = byteSize;
        this.createdAt = Instant.now();
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "s3_key", nullable = false)
    private String s3Key;

    @Column(nullable = false)
    private String imageName;

    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(nullable = false)
    private String contentType;

    @Column(nullable = false)
    private long byteSize;

    @Column(nullable = false)
    private Instant createdAt;

    @Setter
    @OneToOne
    @JoinColumn(name = "completed_image_id")
    private Image completedImage;
}
