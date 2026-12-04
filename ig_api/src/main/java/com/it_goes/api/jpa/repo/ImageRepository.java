package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.Image;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ImageRepository extends JpaRepository<Image, Long> {
    /** Owned images older than the cutoff that are in no trip and are no one's profile photo. */
    @Query("select i from Image i where i.createdAt < :cutoff and i.owner is not null and not exists " +
            "(select t from Trip t join t.images attached where attached = i) and not exists " +
            "(select u from User u where u.profileImage = i)")
    List<Image> findAbandoned(Instant cutoff);

    @Query("select count(t) from Trip t join t.images i where i.id = :imageId")
    long countAttachedTrips(Long imageId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Image i where i.id = :id")
    Optional<Image> findLockedById(Long id);

    @Query(value = """
        SELECT i.id FROM image i
        JOIN image_trip it ON i.id = it.image_id
        JOIN trip t ON t.id = it.trip_id
        WHERE (:locationId IS NULL OR t.location_id = :locationId)
        AND (:seasonId IS NULL OR t.season_id = :seasonId)
        GROUP BY i.id
        ORDER BY MAX(t.date_of_trip) DESC, i.id DESC
        """,
        countQuery = """
        SELECT COUNT(DISTINCT i.id) FROM image i
        JOIN image_trip it ON i.id = it.image_id
        JOIN trip t ON t.id = it.trip_id
        WHERE (:locationId IS NULL OR t.location_id = :locationId)
        AND (:seasonId IS NULL OR t.season_id = :seasonId)
        """,
        nativeQuery = true)
    Page<Long> findGalleryIdsNewest(@Param("locationId") Long locationId,
                                    @Param("seasonId") Long seasonId, Pageable pageable);

    @Query(value = """
        SELECT i.id FROM image i
        JOIN image_trip it ON i.id = it.image_id
        JOIN trip t ON t.id = it.trip_id
        WHERE (:locationId IS NULL OR t.location_id = :locationId)
        AND (:seasonId IS NULL OR t.season_id = :seasonId)
        GROUP BY i.id
        ORDER BY MAX(t.date_of_trip) ASC, i.id ASC
        """,
        countQuery = """
        SELECT COUNT(DISTINCT i.id) FROM image i
        JOIN image_trip it ON i.id = it.image_id
        JOIN trip t ON t.id = it.trip_id
        WHERE (:locationId IS NULL OR t.location_id = :locationId)
        AND (:seasonId IS NULL OR t.season_id = :seasonId)
        """,
        nativeQuery = true)
    Page<Long> findGalleryIdsOldest(@Param("locationId") Long locationId,
                                    @Param("seasonId") Long seasonId, Pageable pageable);

    @Query("SELECT DISTINCT i FROM Image i LEFT JOIN FETCH i.trips WHERE i.id IN :ids")
    List<Image> findByIdsWithTrips(@Param("ids") List<Long> ids);
}
