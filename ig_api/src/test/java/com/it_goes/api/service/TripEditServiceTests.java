package com.it_goes.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.it_goes.api.dto.UpdateTripRequest;
import com.it_goes.api.jpa.model.*;
import com.it_goes.api.jpa.repo.*;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.NotFoundException;
import com.it_goes.api.util.enums.Country;
import com.it_goes.api.util.enums.State;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.locationtech.jts.geom.Coordinate;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripEditServiceTests {
    @Mock TripRepository trips;
    @Mock UserRepository users;
    @Mock LocationRepository locations;
    @Mock LocationService locationService;
    @Mock SeasonRepository seasons;
    @InjectMocks TripServiceImpl service;

    @Test
    void onlyAuthorCanEditOrDelete() throws Exception {
        Trip trip = new Trip("Original", new User("alice", "a@example.com", "hash", "Alice", "A", null),
                new Location("Beehive", State.MT, Country.US), LocalDate.of(2025, 1, 10));
        when(trips.findById(7L)).thenReturn(Optional.of(trip));
        var body = new ObjectMapper().readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"New story","format":0}]}]}}
                """);
        var update = new UpdateTripRequest("Changed", LocalDate.of(2025, 1, 11), 3L, null, List.of(), body, null, false);
        assertThatThrownBy(() -> service.updateTrip("bob", 7L, update)).isInstanceOf(AccountRequestException.class)
                .hasMessageContaining("author");
        assertThatThrownBy(() -> service.deleteTrip("bob", 7L)).isInstanceOf(AccountRequestException.class)
                .hasMessageContaining("author");
        assertThat(trip.getTitle()).isEqualTo("Original");
        verify(trips, never()).delete(any());
    }

    @Test
    void missingTripCannotBeEditedOrDeleted() {
        when(trips.findById(7L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteTrip("alice", 7L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void authorEditChangesSeasonParticipantsAndStory() throws Exception {
        User author = new User("alice", "a@example.com", "hash", "Alice", "A", null);
        User former = new User("bob", "b@example.com", "hash", "Bob", "B", null);
        User companion = new User("cara", "c@example.com", "hash", "Cara", "C", null);
        Location place = new Location("Beehive", State.MT, Country.US);
        ReflectionTestUtils.setField(author, "id", 1L);
        ReflectionTestUtils.setField(former, "id", 2L);
        ReflectionTestUtils.setField(companion, "id", 3L);
        ReflectionTestUtils.setField(place, "id", 4L);
        Trip trip = new Trip("Original", author, place, LocalDate.of(2025, 9, 30));
        trip.setDescription("Old story");
        var oldRoute = com.it_goes.api.util.RouteGeometry.fromLineString(
                TripService.gf.createLineString(new Coordinate[]{new Coordinate(1, 1), new Coordinate(2, 2)}));
        trip.setRoute(oldRoute);
        trip.addUser(former);
        when(trips.findById(7L)).thenReturn(Optional.of(trip));
        when(locations.findById(4L)).thenReturn(Optional.of(place));
        when(users.findAllById(List.of(3L))).thenReturn(List.of(companion));
        when(seasons.findOrCreate(2025)).thenReturn(new Season(2025));
        when(trips.getTripRoute(7L)).thenReturn(Optional.empty());
        var body = new ObjectMapper().readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"New story","format":0}]}]}}
                """);

        var result = service.updateTrip("alice", 7L, new UpdateTripRequest("Changed", LocalDate.of(2025, 10, 1),
                4L, null, List.of(3L), body, null, false));

        assertThat(result.title()).isEqualTo("Changed");
        assertThat(result.desc()).isEqualTo("New story");
        assertThat(result.peopleInvolved()).containsExactly("cara");
        assertThat(trip.getSeason().getStartDate()).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(trip.getRoute()).isSameAs(oldRoute);
        verify(trips).saveAndFlush(trip);
    }

    @Test
    void authorCanDelete() {
        Trip trip = new Trip("Original", new User("alice", "a@example.com", "hash", "Alice", "A", null),
                new Location("Beehive", State.MT, Country.US), LocalDate.of(2025, 1, 10));
        when(trips.findById(7L)).thenReturn(Optional.of(trip));
        service.deleteTrip("alice", 7L);
        verify(trips).delete(trip);
    }
}
