package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.ImageUploadIntent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ImageUploadIntentRepository extends JpaRepository<ImageUploadIntent, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from ImageUploadIntent i where i.id = :id")
    Optional<ImageUploadIntent> findLockedById(Long id);

    List<ImageUploadIntent> findByCreatedAtBefore(Instant cutoff);
}
