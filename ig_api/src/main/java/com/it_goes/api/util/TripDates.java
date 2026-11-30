package com.it_goes.api.util;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;

/**
 * Dates come from the user's browser in their own time zone, which the server doesn't know.
 * A date is accepted if it is today somewhere in the world: the latest one is today in UTC+14,
 * the furthest-ahead zone. This blocks real future dates without depending on the server's zone.
 */
public final class TripDates {
    private static final ZoneOffset FURTHEST_AHEAD = ZoneOffset.ofHours(14);

    private TripDates() {
    }

    public static boolean isInFuture(LocalDate date) {
        return isInFuture(date, Clock.systemUTC());
    }

    static boolean isInFuture(LocalDate date, Clock clock) {
        return date.isAfter(LocalDate.now(clock.withZone(FURTHEST_AHEAD)));
    }
}
