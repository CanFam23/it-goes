package com.it_goes.api.service;

import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HealthServiceTests {
    @Test
    void reachableWhenConnectionIsValidAndReturnsItToPool() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.isValid(HealthService.DB_TIMEOUT_SECONDS)).thenReturn(true);
        assertThat(new HealthService(ds).databaseReachable()).isTrue();
        verify(c).close();
    }

    @Test
    void unreachableWhenConnectionIsInvalid() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection c = mock(Connection.class);
        when(ds.getConnection()).thenReturn(c);
        when(c.isValid(HealthService.DB_TIMEOUT_SECONDS)).thenReturn(false);
        assertThat(new HealthService(ds).databaseReachable()).isFalse();
    }

    @Test
    void stalledPoolTimesOutInsteadOfHanging() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenAnswer(inv -> { Thread.sleep(5_000); return null; });
        long start = System.nanoTime();
        assertThat(new HealthService(ds, Duration.ofMillis(200)).databaseReachable()).isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void unreachableWhenPoolCannotConnect() throws Exception {
        DataSource ds = mock(DataSource.class);
        when(ds.getConnection()).thenThrow(new SQLException("Connection refused"));
        assertThat(new HealthService(ds).databaseReachable()).isFalse();
    }
}
