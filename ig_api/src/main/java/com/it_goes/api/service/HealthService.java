package com.it_goes.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Service
public class HealthService {
    static final int DB_TIMEOUT_SECONDS = 2;
    private static final Duration DEFAULT_CHECK_LIMIT = Duration.ofSeconds(3);

    private final Logger logger = LoggerFactory.getLogger(HealthService.class);
    private final DataSource dataSource;
    private final Duration checkLimit;
    // Checks run off the request thread so a stalled pool (which waits up to Hikari's
    // connection timeout, 30s by default) can't stall the readiness probe. Daemon threads,
    // so a hung check never blocks shutdown.
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "readiness-check");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public HealthService(DataSource dataSource) {
        this(dataSource, DEFAULT_CHECK_LIMIT);
    }

    HealthService(DataSource dataSource, Duration checkLimit) {
        this.dataSource = dataSource;
        this.checkLimit = checkLimit;
    }

    /** True when a pooled connection can be borrowed and validated within the check limit (3s). */
    public boolean databaseReachable() {
        return CompletableFuture.supplyAsync(this::check, executor)
                .completeOnTimeout(false, checkLimit.toMillis(), TimeUnit.MILLISECONDS)
                .join();
    }

    private boolean check() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(DB_TIMEOUT_SECONDS);
        } catch (SQLException | RuntimeException ex) {
            logger.warn("Readiness check: database unreachable: {}", ex.getMessage());
            return false;
        }
    }
}
