package com.it_goes.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.it_goes.api.dto.CreateTripRequest;
import com.it_goes.api.dto.UpdateTripRequest;
import com.it_goes.api.jpa.model.Image;
import com.it_goes.api.jpa.model.Location;
import com.it_goes.api.jpa.model.User;
import com.it_goes.api.jpa.repo.ImageRepository;
import com.it_goes.api.jpa.repo.LocationRepository;
import com.it_goes.api.jpa.repo.TripRepository;
import com.it_goes.api.jpa.repo.UserRepository;
import com.it_goes.api.util.enums.Country;
import com.it_goes.api.util.enums.State;
import com.it_goes.api.util.exception.AccountRequestException;
import com.it_goes.api.util.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {
        "jwt.secret=dGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQtdGVzdC1zZWNyZXQ=",
        "jwt.expirationMs=3600000"
})
@EnabledIfEnvironmentVariable(named = "IT_GOES_TX_TEST_DB_URL", matches = ".+")
class TripEditPersistenceTests {
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("IT_GOES_TX_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv("IT_GOES_TX_TEST_DB_USER"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("IT_GOES_TX_TEST_DB_PASSWORD", ""));
    }

    @Autowired TripService service;
    @Autowired TripRepository trips;
    @Autowired UserRepository users;
    @Autowired LocationRepository locations;
    @Autowired ImageRepository images;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;
    @Autowired ObjectMapper mapper;

    @Test
    void editingAndDeletingRecalculateReadsAndRemoveJoinRows() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        User author = users.save(new User("author_" + suffix, "a_" + suffix + "@example.com", "hash", "Author", suffix, null));
        User companion = users.save(new User("companion_" + suffix, "b_" + suffix + "@example.com", "hash", "Companion", suffix, null));
        Location place = locations.save(new Location("Audit " + suffix, State.MT, Country.US));
        var body = mapper.readTree("""
                {"root":{"type":"root","children":[{"type":"paragraph","children":[{"type":"text","text":"A story","format":0}]}]}}
                """);
        var route = mapper.readTree("""
                {"type":"LineString","coordinates":[[-111.4,45.3],[-111.5,45.4]]}
                """);
        var created = service.createTrip(author.getUsername(), new CreateTripRequest("Original", LocalDate.of(2025, 9, 30),
                place.getId(), List.of(companion.getId()), body, route));
        Long id = created.id();
        Image image = images.save(new Image("audit/" + suffix, "Audit image"));
        transaction.executeWithoutResult(status -> {
            var trip = trips.findById(id).orElseThrow();
            trip.addImage(image);
            trips.saveAndFlush(trip);
        });

        assertThat(service.getAllTripFeatureRoutes(null).path("features").toString()).contains("\"id\":" + id);
        // The season filter loads trips through a custom query; their large-object body must still be readable.
        Long seasonId = jdbc.queryForObject("select season_id from trip where id = ?", Long.class, id);
        assertThat(service.getAllTripFeatureRoutes(seasonId).path("features").toString()).contains("\"id\":" + id);

        String rollbackPlace = "Rollback " + suffix;
        var invalidRoute = mapper.readTree("""
                {"type":"LineString","coordinates":[]}
                """);
        assertThatThrownBy(() -> service.updateTrip(author.getUsername(), id,
                new UpdateTripRequest("Should roll back", LocalDate.of(2025, 10, 1), null,
                        new CreateTripRequest.NewLocation(rollbackPlace, Country.FR, null),
                        List.of(companion.getId()), body, invalidRoute, false)))
                .isInstanceOf(AccountRequestException.class);
        assertThat(service.getTrip(id).title()).isEqualTo("Original");
        assertThat(locations.existsByNameIgnoreCaseAndStateAndCountry(rollbackPlace, null, Country.FR)).isFalse();

        var moved = service.updateTrip(author.getUsername(), id, new UpdateTripRequest("Edited", LocalDate.of(2025, 10, 1),
                place.getId(), null, List.of(companion.getId()), body, null, false));
        assertThat(moved.route()).isNotNull();
        assertThat(service.getAllTripFeatureRoutes(null).path("features").toString())
                .contains("\"title\":\"Edited\"").contains("\"date\":\"2025-10-01\"");
        assertThat(users.getDaysSkied(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 1))
                .stream().map(row -> row.getFirstName()).toList()).contains("Author", "Companion");

        var updated = service.updateTrip(author.getUsername(), id, new UpdateTripRequest("Edited", LocalDate.of(2025, 10, 1),
                place.getId(), null, List.of(), body, null, true));

        assertThat(updated.title()).isEqualTo("Edited");
        assertThat(updated.route()).isNull();
        assertThat(updated.participantIds()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT s.start_date FROM season s JOIN trip t ON t.season_id = s.id WHERE t.id = ?",
                LocalDate.class, id)).isEqualTo(LocalDate.of(2025, 10, 1));
        assertThat(service.getAllTripFeatureRoutes(null).path("features").toString()).doesNotContain("\"id\":" + id);
        assertThat(users.getDaysSkied(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 1))
                .stream().map(row -> row.getFirstName()).toList()).contains("Author").doesNotContain("Companion");
        assertThat(users.getDaysSkied(LocalDate.of(2025, 9, 30), LocalDate.of(2025, 9, 30))
                .stream().map(row -> row.getFirstName()).toList()).doesNotContain("Author", "Companion");

        service.deleteTrip(author.getUsername(), id);

        assertThatThrownBy(() -> service.getTrip(id)).isInstanceOf(NotFoundException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM trip_users WHERE trip_id = ?", Integer.class, id)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM image_trip WHERE trip_id = ?", Integer.class, id)).isZero();
        assertThat(images.existsById(image.getId())).isTrue();
        assertThat(users.getDaysSkied(LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 1))
                .stream().map(row -> row.getFirstName()).toList()).doesNotContain("Author");
    }
}
