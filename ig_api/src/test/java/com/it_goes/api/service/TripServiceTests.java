package com.it_goes.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.it_goes.api.dto.TripDto;
import com.it_goes.api.dto.TripSummaryDto;
import com.it_goes.api.jpa.model.*;
import com.it_goes.api.jpa.repo.TripRepository;
import com.it_goes.api.jpa.projection.GeoJsonDistanceElevation;
import com.it_goes.api.util.enums.Country;
import com.it_goes.api.util.enums.State;
import com.it_goes.api.util.exception.NotFoundException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.LineString;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.*;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class TripServiceTests {

    @Mock
    TripRepository tripRepo;

    @InjectMocks
    private TripServiceImpl tripService;

    private static User user;
    private static Location location;

    @BeforeAll
    static void setUp(){
        ImageService.setBaseUrl("https://images.example.test");
        user = new User("test","test@test.com","hash",
                "john","doe",new Image("key","name"));
        location = new Location("test mtn", State.MT, Country.US);
        location.setLocation(67, 67);
    }

    @Test
    void getTrip_tripFound_returnsDto(){
        final Trip t = new Trip("title",user,location, LocalDate.of(2025,1,1));

        when(tripRepo.findById(1L)).thenReturn(Optional.of(t));

        final TripDto dto = tripService.getTrip(1L);

        assertThat(dto.title()).isEqualTo("title");
        verify(tripRepo, times(1)).findById(1L);
    }

    @Test
    void locationWithoutStateOrCoordinatesStillRendersTrip() {
        Location frenchLocation = new Location("Chamonix", null, Country.FR);
        Trip trip = new Trip("French trip", user, frenchLocation, LocalDate.of(2025, 1, 1));

        assertThat(TripService.toTripSummaryDto(trip).stateCountry()).isEqualTo("France");
        assertThat(TripService.toTripDto(trip, null).location()).isNull();
    }

    @Test
    void getTrip_tripNotFound_throwsException(){
        when(tripRepo.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> tripService.getTrip(2L)).isInstanceOf(NotFoundException.class);
        verify(tripRepo, times(1)).findById(2L);
    }

    @Test
    void getTrip_nullId_throwsException(){
        assertThatThrownBy(() -> tripService.getTrip(null)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findById(any());
    }

    @Test
    void getTrip_invalidID_throwsException(){
        assertThatThrownBy(() -> tripService.getTrip(-1L)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findById(-1L);

        assertThatThrownBy(() -> tripService.getTrip(0L)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findById(0L);
    }

    @Test
    void getTrip_maxLongVal_returnsDto(){
        final Trip t = new Trip("title",user,location, LocalDate.of(2025,1,1));

        when(tripRepo.findById(Long.MAX_VALUE)).thenReturn(Optional.of(t));

        final TripDto dto = tripService.getTrip(Long.MAX_VALUE);

        assertThat(dto.title()).isEqualTo("title");
        verify(tripRepo, times(1)).findById(9223372036854775807L);
    }

    @Test
    void getTripSummaries_returnsPageDto(){
        final Pageable pageable = PageRequest.of(0, 2, Sort.by("dateOfTrip").descending());
        final List<Trip> trips = List.of(
                new Trip("Bridger Bowl", user, location, LocalDate.of(2025,1,1)),
                new Trip("Big Sky", user, location, LocalDate.of(2025,2,1))
        );
        final Page<Trip> page = new PageImpl<>(trips, pageable, 2);

        when(tripRepo.findAllByOrderByDateOfTripDesc(any(Pageable.class))).thenReturn(page);

        final Page<TripSummaryDto> tripsFound = tripService.getTripSummaries(2, 0, null);

        assertThat(tripsFound.getTotalElements()).isEqualTo(trips.size());
        assertThat(tripsFound.getContent().get(0).title()).isEqualTo("Bridger Bowl");
        assertThat(tripsFound.getContent().get(1).title()).isEqualTo("Big Sky");
        assertThat(tripsFound.getNumber()).isEqualTo(0);

        verify(tripRepo).findAllByOrderByDateOfTripDesc(any(Pageable.class));
    }

    @Test
    void getTripSummaries_noneFound_returnsEmptyPage(){
        when(tripRepo.findAllByOrderByDateOfTripDesc(any(Pageable.class)))
                .thenReturn(Page.empty());

        assertThat(tripService.getTripSummaries(2, 0, null).getContent()).isEmpty();
        verify(tripRepo, times(1)).findAllByOrderByDateOfTripDesc(any(Pageable.class));
    }

    @Test
    void getTripSummaries_invalidPageSize(){
        assertThatThrownBy(() -> tripService.getTripSummaries(-1, 0, null)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findAllByOrderByDateOfTripDesc(any(Pageable.class));

        assertThatThrownBy(() -> tripService.getTripSummaries(TripService.MIN_NUM_TRIPS - 1, 0, null)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findAllByOrderByDateOfTripDesc(any(Pageable.class));

        assertThatThrownBy(() -> tripService.getTripSummaries(TripService.MAX_NUM_TRIPS + 1, 0, null)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findAllByOrderByDateOfTripDesc(any(Pageable.class));
    }

    @Test
    void getTripSummaries_invalidPageNum(){
        assertThatThrownBy(() -> tripService.getTripSummaries(2, -1, null)).isInstanceOf(IllegalArgumentException.class);
        verify(tripRepo, never()).findAllByOrderByDateOfTripDesc(any(Pageable.class));
    }

    @Test
    void getTripSummaries_pageNotFound(){
        when(tripRepo.findAllByOrderByDateOfTripDesc(any(Pageable.class)))
                .thenReturn(Page.empty());

        assertThat(tripService.getTripSummaries(3, 1, null).getContent()).isEmpty();
        verify(tripRepo, times(1)).findAllByOrderByDateOfTripDesc(any(Pageable.class));
    }

    // toLineString tests

    @Test
    void toLineString_validPath(){
        final ClassPathResource resource = new ClassPathResource("tracks/test_route.gpx");

        Path path = null;
        try {
            path = resource.getFile().toPath();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        final LineString ls = TripService.toLineString(path);

        assertNotNull(ls, "LineString returned should not be null after a valid gpx file with gpx tracks is given!");

        final Coordinate[] coords = ls.getCoordinates();

        for (Coordinate c: coords){
            assertTrue(c.isValid());
            assertNotEquals(c.getY(), 0);
            assertNotEquals(c.getM(), 0);
        }
    }

    @Test
    void toLineString_invalidPath_returnsNull(){
        Path testFile;
        try {
            testFile = Files.createTempFile("test_gpx",".gpx");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        final LineString ls = TripService.toLineString(testFile);

        assertNull(ls, "toLineString should return null if the given file is not found or invalid");
    }

    @Test
    void toLineString_notGpxFile_returnsNull(){
        Path testFile;
        try {
            testFile = Files.createTempFile("test_gpx",".pdf");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        final LineString ls = TripService.toLineString(testFile);

        assertNull(ls, "toLineString should return null if the given file is not a gpx file");
    }

    @Test
    void toLineString_nullFile_returnsNull(){
        final Path testFile = null;

        final LineString ls = TripService.toLineString(testFile);

        assertNull(ls, "toLineString should return null if the given file is null");
    }

    @Test
    void toTripSummaryDto_validTrip() {
        final Trip trip = new Trip("Title", user, location, LocalDate.of(2025, 1, 1));
        trip.setDescription("A fun day");
        trip.setCoverImageKey("img123");

        final TripSummaryDto dto = TripService.toTripSummaryDto(trip);

        assertThat(dto.title()).isEqualTo("Title");
        assertThat(dto.desc()).isEqualTo("A fun day");
        assertThat(dto.locationName()).isEqualTo(location.getName());
        assertThat(dto.dateOfTrip()).isEqualTo(LocalDate.of(2025, 1, 1));
    }

    @Test
    void toTripDto_validTripAndRoute() {
        final Trip trip = new Trip("Title", user, location, LocalDate.of(2025, 1, 1));
        trip.setDescription("abc");
        trip.setCoverImageKey("covers/trip.jpg");
        trip.setDatePosted(LocalDate.of(2025, 1, 2));
        trip.setDateUpdated(LocalDate.of(2025, 1, 3));

        final User u2 = new User("alice", "a@a.com","h","a","b", null);
        final User u3 = new User("bob", "b@b.com","h","c","d", null);
        ReflectionTestUtils.setField(u2, "id", 2L);
        ReflectionTestUtils.setField(u3, "id", 3L);

        trip.addUser(u2);
        trip.addUser(u3);
        assertThat(trip.addUser(user)).isFalse();

        final JsonNode route = mock(JsonNode.class);

        final TripDto dto = TripService.toTripDto(trip, route);

        assertThat(dto.title()).isEqualTo("Title");
        assertThat(dto.desc()).isEqualTo("abc");
        assertThat(dto.locationName()).isEqualTo(location.getName());
        assertThat(dto.dateOfTrip()).isEqualTo(LocalDate.of(2025,1,1));
        assertThat(dto.datePosted()).isEqualTo(LocalDate.of(2025,1,2));
        assertThat(dto.dateUpdated()).isEqualTo(LocalDate.of(2025,1,3));

        assertThat(dto.authorUsername()).isEqualTo(user.getUsername());
        assertThat(dto.peopleInvolved()).containsExactlyInAnyOrder("alice", "bob");
        assertThat(dto.authorName()).isEqualTo("john doe");
        assertThat(dto.companionNames()).containsExactlyInAnyOrder("a b", "c d");
        assertThat(dto.participantIds()).containsExactly(2L, 3L);

        assertThat(dto.route()).isSameAs(route);
        assertThat(dto.imageURL()).isEqualTo(ImageService.buildImageUrl("covers/trip.jpg"));

        assertThat(dto.location()).containsExactly(
                location.getLocation().getX(),  // lon
                location.getLocation().getY()   // lat
        );
    }

    @Test
    void toTripDto_nullRoute() {
        final Trip trip = new Trip("T", user, location, LocalDate.of(2025, 1, 1));

        final TripDto dto = TripService.toTripDto(trip, null);

        assertThat(dto.route()).isNull();
        assertThat(dto.routeStats()).isNull();
    }

    @Test
    void toTripDto_routeStatsInMilesAndFeet() throws Exception {
        final Trip trip = new Trip("T", user, location, LocalDate.of(2025, 1, 1));
        // Due north 0.01 degrees (about 1.1 km), down 100 m, then up 50 m.
        trip.setRoute(com.it_goes.api.util.RouteGeometry.fromGeoJson(new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
                {"type":"LineString","coordinates":[[0,0,2000],[0,0.005,1900],[0,0.01,1950]]}
                """)));

        final TripDto.RouteStats stats = TripService.toTripDto(trip, null).routeStats();

        assertThat(stats.distance()).isCloseTo(0.691, within(0.001));
        assertThat(stats.descent()).isCloseTo(328.08, within(0.01));
        assertThat(stats.climb()).isCloseTo(164.04, within(0.01));
    }

    @Test
    void toTripSummaryDto_nullTrip_throwsNpe() {
        assertThatThrownBy(() -> TripService.toTripSummaryDto(null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void toTripDto_nullTrip_throwsNpe() {
        assertThatThrownBy(() -> TripService.toTripDto(null, mock(JsonNode.class)))
                .isInstanceOf(NullPointerException.class);
    }

    private static List<Long> featureIds(JsonNode features) {
        final List<Long> ids = new java.util.ArrayList<>();
        features.forEach(feature -> ids.add(feature.get("properties").get("id").asLong()));
        return ids;
    }

    private static GeoJsonDistanceElevation route(long tripId, Double meters, Double climbM, Double descentM) {
        final GeoJsonDistanceElevation route = mock(GeoJsonDistanceElevation.class);
        lenient().when(route.getTripId()).thenReturn(tripId);
        // Lenient: a test only reads the values of routes that become features.
        lenient().when(route.getGeojson()).thenReturn(
                "{\"type\":\"MultiLineString\",\"coordinates\":[[[1,2],[3,4]],[[5,6],[7,8]]]}");
        lenient().when(route.getDistanceM()).thenReturn(meters);
        lenient().when(route.getClimbM()).thenReturn(climbM);
        lenient().when(route.getDescentM()).thenReturn(descentM);
        return route;
    }

    private static GeoJsonDistanceElevation route(long tripId) {
        return route(tripId, 1000.0, null, null);
    }

    @Test
    void getAllTripFeatureRoutes_buildsEachFeatureFromItsTripAndRoute() {
        final Trip trip = new Trip("Powder Day", user, location, LocalDate.of(2025, 2, 3));
        ReflectionTestUtils.setField(trip, "id", 7L);
        when(tripRepo.findAll()).thenReturn(List.of(trip));
        final List<GeoJsonDistanceElevation> routes = List.of(route(7, 1609.344, 100.0, 1000.0));
        when(tripRepo.getAllTripRoutes()).thenReturn(routes);

        final JsonNode feature = tripService.getAllTripFeatureRoutes(null).get("features").get(0);

        assertThat(feature.get("type").asText()).isEqualTo("Feature");
        final JsonNode properties = feature.get("properties");
        assertThat(properties.get("id").asLong()).isEqualTo(7);
        assertThat(properties.get("title").asText()).isEqualTo("Powder Day");
        assertThat(properties.get("date").asText()).isEqualTo("2025-02-03");
        assertThat(properties.get("locationName").asText()).isEqualTo(location.toString());
        // Stored in metres, sent in miles and feet.
        assertThat(properties.get("distance").asDouble()).isCloseTo(1.0, within(1e-6));
        assertThat(properties.get("climb").asDouble()).isCloseTo(328.08, within(0.01));
        assertThat(properties.get("descent").asDouble()).isCloseTo(3280.84, within(0.01));
        // The stored overview line is passed through as the geometry, segments intact.
        assertThat(feature.get("geometry").get("type").asText()).isEqualTo("MultiLineString");
        assertThat(feature.get("geometry").get("coordinates").get(1).get(0).get(0).asInt()).isEqualTo(5);
    }

    @Test
    void getAllTripFeatureRoutes_leavesOutClimbAndDescentWithoutElevation() {
        final Trip trip = new Trip("Flat", user, location, LocalDate.of(2025, 2, 3));
        ReflectionTestUtils.setField(trip, "id", 7L);
        when(tripRepo.findAll()).thenReturn(List.of(trip));
        final List<GeoJsonDistanceElevation> routes = List.of(route(7));
        when(tripRepo.getAllTripRoutes()).thenReturn(routes);

        final JsonNode properties = tripService.getAllTripFeatureRoutes(null).get("features").get(0).get("properties");

        assertThat(properties.has("distance")).isTrue();
        assertThat(properties.has("climb")).isFalse();
        assertThat(properties.has("descent")).isFalse();
    }

    @Test
    void getAllTripFeatureRoutes_skipsTripsWithoutARouteAndKeepsTripOrder() {
        final Trip noRoute = new Trip("No GPS", user, location, LocalDate.of(2025, 1, 3));
        final Trip later = new Trip("Later", user, location, LocalDate.of(2025, 1, 2));
        final Trip earlier = new Trip("Earlier", user, location, LocalDate.of(2025, 1, 1));
        ReflectionTestUtils.setField(noRoute, "id", 3L);
        ReflectionTestUtils.setField(later, "id", 2L);
        ReflectionTestUtils.setField(earlier, "id", 1L);
        when(tripRepo.findAll()).thenReturn(List.of(noRoute, later, earlier));
        final List<GeoJsonDistanceElevation> routes = List.of(route(1), route(2));
        when(tripRepo.getAllTripRoutes()).thenReturn(routes);

        final JsonNode features = tripService.getAllTripFeatureRoutes(null).get("features");

        assertThat(featureIds(features)).containsExactly(2L, 1L);
    }

    @Test
    void getAllTripFeatureRoutes_seasonFilterLeavesOutOtherSeasonsRoutes() {
        final Trip inSeason = new Trip("In season", user, location, LocalDate.of(2025, 1, 1));
        ReflectionTestUtils.setField(inSeason, "id", 1L);
        when(tripRepo.findAllBySeasonId(5L)).thenReturn(List.of(inSeason));
        // Routes are loaded for every trip; only the season's trips become features.
        final List<GeoJsonDistanceElevation> routes = List.of(route(1), route(2));
        when(tripRepo.getAllTripRoutes()).thenReturn(routes);

        final JsonNode features = tripService.getAllTripFeatureRoutes(5L).get("features");

        assertThat(featureIds(features)).containsExactly(1L);
        verify(tripRepo, never()).findAll();
    }

    @Test
    void getAllTripFeatureRoutes_includesEveryStoredRoute() {
        final Trip first = new Trip("First", user, location, LocalDate.of(2025, 1, 1));
        final Trip second = new Trip("Second", user, location, LocalDate.of(2025, 1, 2));
        ReflectionTestUtils.setField(first, "id", 1L);
        ReflectionTestUtils.setField(second, "id", 2L);
        when(tripRepo.findAll()).thenReturn(List.of(first, second));
        final List<GeoJsonDistanceElevation> routes = List.of(route(1), route(2));
        when(tripRepo.getAllTripRoutes()).thenReturn(routes);

        final JsonNode features = tripService.getAllTripFeatureRoutes(null).get("features");

        assertThat(features).hasSize(2);
    }

    @Test
    void getAllTripFeatureRoutes_noTripsReturnsEmptyCollection() {
        when(tripRepo.findAll()).thenReturn(List.of());
        when(tripRepo.getAllTripRoutes()).thenReturn(List.of());

        final JsonNode result = tripService.getAllTripFeatureRoutes(null);

        assertThat(result.get("type").asText()).isEqualTo("FeatureCollection");
        assertThat(result.get("features")).isEmpty();
    }

    @Test
    void getAllTripFeatureRoutes_malformedRouteIsAnError() {
        final Trip trip = new Trip("Trip", user, location, LocalDate.of(2025, 1, 1));
        ReflectionTestUtils.setField(trip, "id", 7L);
        when(tripRepo.findAll()).thenReturn(List.of(trip));
        final GeoJsonDistanceElevation route = mock(GeoJsonDistanceElevation.class);
        when(route.getTripId()).thenReturn(7L);
        when(route.getGeojson()).thenReturn("invalid json");
        when(tripRepo.getAllTripRoutes()).thenReturn(List.of(route));

        assertThatThrownBy(() -> tripService.getAllTripFeatureRoutes(null))
                .isInstanceOf(IllegalStateException.class);
    }

}
