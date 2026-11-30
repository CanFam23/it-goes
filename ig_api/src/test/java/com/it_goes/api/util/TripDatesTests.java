package com.it_goes.api.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TripDatesTests {
    // 2026-11-30 03:36 UTC is still 2026-11-29 in Montana (UTC-7) and already 2026-11-30 17:36 in UTC+14.
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T03:36:00Z"), ZoneOffset.UTC);

    @Test
    void acceptsTodayInMontanaAndInUtc() {
        assertFalse(TripDates.isInFuture(LocalDate.of(2026, 11, 29), clock));
        assertFalse(TripDates.isInFuture(LocalDate.of(2026, 11, 30), clock));
    }

    @Test
    void rejectsADateThatHasNotStartedAnywhere() {
        assertTrue(TripDates.isInFuture(LocalDate.of(2026, 12, 1), clock));
    }

    @Test
    void acceptsTheNextDayOnlyOnceUtcPlus14ReachesIt() {
        Clock lateUtc = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
        assertFalse(TripDates.isInFuture(LocalDate.of(2026, 12, 1), lateUtc));
        assertTrue(TripDates.isInFuture(LocalDate.of(2026, 12, 2), lateUtc));
    }
}
