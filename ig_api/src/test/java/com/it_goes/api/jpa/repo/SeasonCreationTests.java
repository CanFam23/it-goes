package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.Season;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers(disabledWithoutDocker = true)
class SeasonCreationTests {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgis/postgis:16-3.4");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired SeasonRepository seasons;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    // The race test commits from other threads, outside the per-test rollback.
    @AfterEach
    void removeCommittedSeasons() {
        new TransactionTemplate(transactions).executeWithoutResult(status -> jdbc.update("DELETE FROM season"));
    }

    @Test
    void findOrCreateCreatesOnceAndThenReuses() {
        Season first = seasons.findOrCreate(2026);
        Season again = seasons.findOrCreate(2026);

        assertThat(first.getId()).isNotNull().isEqualTo(again.getId());
        assertThat(first.getStartDate()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(first.getEndDate()).isEqualTo(LocalDate.of(2027, 9, 30));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM season", Integer.class)).isEqualTo(1);
    }

    @Test
    void theDatabaseRejectsASecondRowForTheSameSeason() {
        jdbc.update("INSERT INTO season (start_date, end_date) VALUES ('2026-10-01', '2027-09-30')");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO season (start_date, end_date) VALUES ('2026-10-01', '2027-09-30')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void seasonBoundaryMatchesTheBackfillMigration() {
        // V8 backfills seasons with date - 9 months; it must agree with Season.startYearOf.
        for (String date : new String[]{"2025-09-30", "2025-10-01", "2025-12-31", "2026-01-01"}) {
            Integer sqlYear = jdbc.queryForObject(
                    "SELECT extract(year FROM ?::date - interval '9 months')::int", Integer.class, date);
            assertThat(sqlYear).as(date).isEqualTo(Season.startYearOf(LocalDate.parse(date)));
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void twoTransactionsCreatingTheSameSeasonGetOneRow() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        CountDownLatch firstInserted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);

        // The first transaction inserts the season and holds its transaction open.
        CompletableFuture<Long> first = CompletableFuture.supplyAsync(() -> tx.execute(status -> {
            Long id = seasons.findOrCreate(2030).getId();
            firstInserted.countDown();
            await(releaseFirst);
            return id;
        }));
        assertThat(firstInserted.await(10, TimeUnit.SECONDS)).isTrue();

        // The second can't see the uncommitted row, so it tries to insert too and waits on the
        // unique index until the first commits. Then its insert does nothing and it reads that row.
        CompletableFuture<Long> second = CompletableFuture.supplyAsync(() -> tx.execute(status ->
                seasons.findOrCreate(2030).getId()));
        Thread.sleep(300);
        assertThat(second).isNotDone();
        releaseFirst.countDown();

        assertThat(second.get(10, TimeUnit.SECONDS)).isEqualTo(first.get(10, TimeUnit.SECONDS));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM season WHERE start_date = '2030-10-01'", Integer.class))
                .isEqualTo(1);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
