package com.it_goes.api.service;

import com.it_goes.api.jpa.model.Location;
import com.it_goes.api.jpa.model.Season;
import com.it_goes.api.jpa.model.SkiDayLog;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.LocationRepository;
import com.it_goes.api.jpa.repo.SeasonRepository;
import com.it_goes.api.jpa.repo.SkiDayLogRepository;
import com.it_goes.api.jpa.repo.UserRepository;
import com.it_goes.api.util.enums.Country;
import com.it_goes.api.util.enums.State;
import com.it_goes.api.util.exception.AccountRequestException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SkiDayServiceTests {
    private final SkiDayLogRepository logs = mock(SkiDayLogRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final LocationRepository locations = mock(LocationRepository.class);
    private final SeasonRepository seasons = mock(SeasonRepository.class);
    private final SkiDayService service = new SkiDayService(logs, users, locations, seasons);
    private final User owner = new User("owner", "owner@example.com", "hash", "Day", "Skier", null);
    private final Location location = new Location("Beehive", State.MT, Country.US);

    @Test
    void createRejectsAnExistingUserDateLocation() {
        LocalDate date = LocalDate.of(2025, 1, 10);
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(locations.findById(2L)).thenReturn(Optional.of(location));
        when(logs.existsByUserAndDateAndLocation(owner, date, location)).thenReturn(true);

        assertThatThrownBy(() -> service.create("owner", date, 2L))
                .isInstanceOf(AccountRequestException.class)
                .hasMessageContaining("already logged");
        verify(logs, never()).save(any());
    }

    @Test
    void anotherUserCannotEditAnEntry() {
        SkiDayLog entry = new SkiDayLog(owner, LocalDate.of(2025, 1, 10), location);
        when(logs.findById(9L)).thenReturn(Optional.of(entry));

        assertThatThrownBy(() -> service.update("stranger", 9L, LocalDate.of(2025, 1, 11), 2L))
                .isInstanceOf(AccountRequestException.class);
        verify(logs, never()).save(any());
    }

    @Test
    void loggingADayMakesSureItsSeasonExists() {
        LocalDate date = LocalDate.of(2026, 12, 5);
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(locations.findById(2L)).thenReturn(Optional.of(location));
        when(logs.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.create("owner", date, 2L);

        verify(seasons).findOrCreate(2026);
    }

    @Test
    void movingADayIntoAnotherSeasonMakesSureThatSeasonExists() {
        SkiDayLog entry = new SkiDayLog(owner, LocalDate.of(2025, 1, 10), location);
        when(logs.findById(9L)).thenReturn(Optional.of(entry));
        when(locations.findById(2L)).thenReturn(Optional.of(location));

        service.update("owner", 9L, LocalDate.of(2025, 11, 2), 2L);

        verify(seasons).findOrCreate(2025);
    }

    @Test
    void aRejectedDayDoesNotCreateASeason() {
        LocalDate date = LocalDate.of(2025, 1, 10);
        when(users.findByUsername("owner")).thenReturn(Optional.of(owner));
        when(locations.findById(2L)).thenReturn(Optional.of(location));
        when(logs.existsByUserAndDateAndLocation(owner, date, location)).thenReturn(true);

        assertThatThrownBy(() -> service.create("owner", date, 2L)).isInstanceOf(AccountRequestException.class);
        verifyNoInteractions(seasons);
    }

    @Test
    void seasonsStartInOctober() {
        assertThat(Season.startYearOf(LocalDate.of(2026, 9, 30))).isEqualTo(2025);
        assertThat(Season.startYearOf(LocalDate.of(2026, 10, 1))).isEqualTo(2026);
        assertThat(Season.startYearOf(LocalDate.of(2027, 1, 1))).isEqualTo(2026);
    }
}
