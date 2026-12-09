package com.it_goes.api.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.MultiLineString;

import static org.assertj.core.api.Assertions.*;

class RouteGeometryTests {
    private final ObjectMapper mapper = new ObjectMapper();

    private MultiLineString parse(String json) throws Exception {
        return RouteGeometry.fromGeoJson(mapper.readTree(json));
    }

    @Test
    void keepsSegmentsElevationAndTime() throws Exception {
        MultiLineString route = parse("""
                {"type":"MultiLineString","coordinates":[
                  [[-111.4,45.3,2400,1700000000],[-111.41,45.31,2390,1700000010]],
                  [[-111.5,45.4,2500,1700000600],[-111.51,45.41,2450,1700000620]]]}
                """);

        assertThat(route.getNumGeometries()).isEqualTo(2);
        Coordinate last = route.getGeometryN(1).getCoordinates()[1];
        assertThat(last.getZ()).isEqualTo(2450);
        assertThat(last.getM()).isEqualTo(1700000620);
        assertThat(route.getSRID()).isEqualTo(4326);
    }

    @Test
    void dropsElevationOrTimeUnlessEveryPointHasIt() throws Exception {
        MultiLineString route = parse("""
                {"type":"MultiLineString","coordinates":[[[-111.4,45.3,2400,null],[-111.41,45.31,null,1700000010]]]}
                """);

        Coordinate first = route.getCoordinates()[0];
        assertThat(first.getZ()).isNaN();
        assertThat(first.getM()).isNaN();
        assertThat(RouteGeometry.vertical(route)).isNull();
    }

    @Test
    void acceptsAPlainLineStringAsOneSegment() throws Exception {
        MultiLineString route = parse("""
                {"type":"LineString","coordinates":[[-111.4,45.3],[-111.5,45.4]]}
                """);

        assertThat(route.getNumGeometries()).isEqualTo(1);
    }

    @Test
    void rejectsMalformedRoutes() {
        for (String json : new String[]{
                "{\"type\":\"Point\",\"coordinates\":[1,2]}",
                "{\"type\":\"MultiLineString\",\"coordinates\":[]}",
                "{\"type\":\"MultiLineString\",\"coordinates\":[[[1,2]]]}",
                "{\"type\":\"LineString\",\"coordinates\":[[200,2],[1,2]]}",
                "{\"type\":\"LineString\",\"coordinates\":[[1,2,\"high\"],[1,2]]}",
                "{\"type\":\"LineString\",\"coordinates\":[[1,2,3,4,5],[1,2]]}"}) {
            assertThatThrownBy(() -> parse(json)).as(json).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void rejectsMoreThanTheMaximumPoints() {
        StringBuilder json = new StringBuilder("{\"type\":\"LineString\",\"coordinates\":[");
        for (int i = 0; i <= RouteGeometry.MAX_POINTS; i++) json.append(i == 0 ? "" : ",").append("[1,2]");
        JsonNode route;
        try {
            route = mapper.readTree(json.append("]}").toString());
        } catch (Exception e) {
            throw new AssertionError(e);
        }

        assertThatThrownBy(() -> RouteGeometry.fromGeoJson(route)).hasMessageContaining("50000");
    }

    @Test
    void distanceSkipsTheGapBetweenSegments() throws Exception {
        // One degree of latitude is about 111.2 km on the mean sphere; the 10-degree gap must not count.
        MultiLineString route = parse("""
                {"type":"MultiLineString","coordinates":[[[0,0],[0,1]],[[0,11],[0,12]]]}
                """);

        assertThat(RouteGeometry.distanceMeters(route)).isCloseTo(2 * 111_195, within(10.0));
    }

    @Test
    void verticalAddsClimbsAndDescentsButIgnoresJitter() throws Exception {
        // Down 300 m with 2 m wobbles, then up 100 m on a second segment that starts 1000 m higher.
        MultiLineString route = parse("""
                {"type":"MultiLineString","coordinates":[
                  [[0,0,2500],[0,0,2502],[0,0,2499],[0,0,2501],[0,0,2400],[0,0,2402],[0,0,2200]],
                  [[0,0,3200],[0,0,3250],[0,0,3248],[0,0,3300]]]}
                """);

        RouteGeometry.Vertical vertical = RouteGeometry.vertical(route);

        assertThat(vertical.descentM()).isEqualTo(300);
        assertThat(vertical.climbM()).isEqualTo(100);
    }

    @Test
    void overviewIsTwoDimensionalSimplifiedAndKeepsSegments() throws Exception {
        // A straight line with a point every ~1 m, plus a second segment.
        StringBuilder points = new StringBuilder();
        for (int i = 0; i <= 1000; i++) points.append(i == 0 ? "" : ",").append("[").append(i * 0.00001).append(",45,2400,").append(i).append("]");
        MultiLineString route = parse("{\"type\":\"MultiLineString\",\"coordinates\":[[" + points
                + "],[[1,46,2000,2000],[1.1,46.1,2100,2100]]]}");

        MultiLineString overview = RouteGeometry.overview(route);

        assertThat(overview.getNumGeometries()).isEqualTo(2);
        assertThat(overview.getGeometryN(0).getNumPoints()).isEqualTo(2);
        assertThat(overview.getCoordinates()[0].getZ()).isNaN();
        assertThat(overview.getSRID()).isEqualTo(4326);
    }
}
