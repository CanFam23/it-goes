package com.it_goes.api.jpa.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.*;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "image")
public class Image {

    public Image(String s3Key, String imageName){
        this.s3Key = s3Key;
        this.imageName = imageName;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Setter
    @Column(name = "s3key", nullable = false)
    private String s3Key;

    @Setter
    @Column(nullable = false)
    private String imageName;

    @Setter
    @ManyToOne
    @JoinColumn(name = "owner_id")
    private User owner;

    @Setter
    private String contentType;

    @Setter
    private Long byteSize;

    @Setter
    private String caption;

    @Setter
    private Instant createdAt;

    @ManyToMany(mappedBy = "images")
    private Set<Trip> trips = new HashSet<>();
}
