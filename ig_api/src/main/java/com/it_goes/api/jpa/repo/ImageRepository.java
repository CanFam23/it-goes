package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.Image;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ImageRepository extends JpaRepository<Image, Long> {
    @Query("select i from Image i where i.createdAt < :cutoff and i.owner is not null and not exists " +
            "(select t from Trip t join t.images attached where attached = i)")
    List<Image> findAbandoned(Instant cutoff);

    @Query("select count(t) from Trip t join t.images i where i.id = :imageId")
    long countAttachedTrips(Long imageId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Image i where i.id = :id")
    Optional<Image> findLockedById(Long id);
}
