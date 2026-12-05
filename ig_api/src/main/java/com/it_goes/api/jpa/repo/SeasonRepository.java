package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.Season;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SeasonRepository extends JpaRepository<Season, Long> {

    List<Season> findAllByOrderByStartDateDesc();

    @Query(value = """
            SELECT * from season
            WHERE EXTRACT(year FROM start_date) = :year
            """, nativeQuery=true)
    Optional<Season> findByStartYear(@Param("year") int year);

    @Modifying
    @Query(value = """
            INSERT INTO season (start_date, end_date) VALUES (:startDate, :endDate)
            ON CONFLICT (start_date) DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(@Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    /**
     * The season starting in {@code year}, created if it doesn't exist. Safe when two requests create
     * the same season at once: the losing insert does nothing (unique start_date) instead of failing,
     * which in Postgres would abort the caller's whole transaction. Call inside a transaction.
     */
    default Season findOrCreate(int year) {
        return findByStartYear(year).orElseGet(() -> {
            Season season = new Season(year);
            insertIfAbsent(season.getStartDate(), season.getEndDate());
            return findByStartYear(year).orElseThrow();
        });
    }
}
