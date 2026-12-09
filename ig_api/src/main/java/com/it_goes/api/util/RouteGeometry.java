package com.it_goes.api.util;

import com.fasterxml.jackson.databind.JsonNode;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.CoordinateXY;
import org.locationtech.jts.geom.CoordinateXYM;
import org.locationtech.jts.geom.CoordinateXYZM;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiLineString;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.simplify.TopologyPreservingSimplifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Trip routes: one line per GPX track segment, each point longitude, latitude, and, when the whole
 * file has them, elevation (Z, metres) and time (M, epoch seconds).
 */
public final class RouteGeometry {

    public static final int MAX_POINTS = 50_000;

    /**
     * How far (in degrees, about 5 m) the overview line drawn on the all-trips map may stray from the
     * recorded track. V9__route_segments_and_overview.sql backfills old routes with the same value.
     */
    public static final double OVERVIEW_TOLERANCE_DEG = 0.00005;

    /** GPS elevation jitters by a few metres; changes smaller than this don't count as climbing or descending. */
    static final double VERTICAL_THRESHOLD_M = 5;

    /** Mean earth radius, the same sphere PostGIS uses for ST_Length(geography, false). */
    private static final double EARTH_RADIUS_M = 6_371_008.8;

    public static final double MILES_PER_METER = 0.0006213712;
    public static final double FEET_PER_METER = 3.280839895;

    private static final GeometryFactory GF = new GeometryFactory(new PrecisionModel(), 4326);

    public record Vertical(double climbM, double descentM) {}

    private RouteGeometry() {}

    /**
     * Reads a GeoJSON LineString or MultiLineString whose points are [lon, lat], optionally followed by
     * elevation and time (either may be null). Elevation is kept only if every point has one, likewise time.
     *
     * @throws IllegalArgumentException if the route is malformed or has more than {@link #MAX_POINTS} points
     */
    public static MultiLineString fromGeoJson(JsonNode route) {
        final String type = route.path("type").asText();
        final JsonNode coordinates = route.path("coordinates");
        if (!coordinates.isArray()) throw new IllegalArgumentException("Route coordinates must be an array");

        final List<JsonNode> segments = new ArrayList<>();
        if ("LineString".equals(type)) segments.add(coordinates);
        else if ("MultiLineString".equals(type)) coordinates.forEach(segments::add);
        else throw new IllegalArgumentException("Route must be a LineString or MultiLineString");

        if (segments.isEmpty()) throw new IllegalArgumentException("Route has no segments");
        int total = 0;
        boolean hasZ = true;
        boolean hasM = true;
        for (JsonNode segment : segments) {
            if (!segment.isArray() || segment.size() < 2) {
                throw new IllegalArgumentException("Each route segment needs at least 2 points");
            }
            total += segment.size();
            if (total > MAX_POINTS) throw new IllegalArgumentException("Route has more than " + MAX_POINTS + " points");
            for (JsonNode point : segment) {
                if (!point.isArray() || point.size() < 2 || point.size() > 4
                        || !point.get(0).isNumber() || !point.get(1).isNumber()
                        || Math.abs(point.get(0).asDouble()) > 180 || Math.abs(point.get(1).asDouble()) > 90
                        || !numberOrNull(point.get(2)) || !numberOrNull(point.get(3))) {
                    throw new IllegalArgumentException("Route point is invalid");
                }
                hasZ &= point.get(2) != null && point.get(2).isNumber();
                hasM &= point.get(3) != null && point.get(3).isNumber();
            }
        }

        final LineString[] lines = new LineString[segments.size()];
        for (int i = 0; i < lines.length; i++) {
            final JsonNode segment = segments.get(i);
            final Coordinate[] points = new Coordinate[segment.size()];
            for (int j = 0; j < points.length; j++) {
                final JsonNode p = segment.get(j);
                points[j] = coordinate(p.get(0).asDouble(), p.get(1).asDouble(),
                        hasZ ? p.get(2).asDouble() : Double.NaN, hasM ? p.get(3).asDouble() : Double.NaN);
            }
            lines[i] = GF.createLineString(points);
        }
        return GF.createMultiLineString(lines);
    }

    /** Wraps a single line (as older code and the seed data produce) as a one-segment route. */
    public static MultiLineString fromLineString(LineString line) {
        return line == null ? null : GF.createMultiLineString(new LineString[]{line});
    }

    /** A 2D copy simplified for the all-trips map. */
    public static MultiLineString overview(MultiLineString route) {
        final LineString[] flat = new LineString[route.getNumGeometries()];
        for (int i = 0; i < flat.length; i++) {
            final Coordinate[] points = route.getGeometryN(i).getCoordinates();
            final Coordinate[] xy = new Coordinate[points.length];
            for (int j = 0; j < points.length; j++) xy[j] = new CoordinateXY(points[j].getX(), points[j].getY());
            flat[i] = GF.createLineString(xy);
        }
        final Geometry simplified = TopologyPreservingSimplifier.simplify(GF.createMultiLineString(flat), OVERVIEW_TOLERANCE_DEG);
        final MultiLineString result = simplified instanceof MultiLineString m
                ? m : GF.createMultiLineString(new LineString[]{(LineString) simplified});
        result.setSRID(4326);
        return result;
    }

    /** Length along each segment in metres; gaps between segments don't count. */
    public static double distanceMeters(MultiLineString route) {
        double total = 0;
        for (int i = 0; i < route.getNumGeometries(); i++) {
            final Coordinate[] points = route.getGeometryN(i).getCoordinates();
            for (int j = 1; j < points.length; j++) total += haversine(points[j - 1], points[j]);
        }
        return total;
    }

    /**
     * Total climb and descent in metres, or null when the route has no elevation. Within each segment, a
     * change counts once the elevation has moved {@link #VERTICAL_THRESHOLD_M} from the last counted point,
     * so GPS jitter doesn't add up; jumps between segments don't count.
     */
    public static Vertical vertical(MultiLineString route) {
        double climb = 0;
        double descent = 0;
        for (int i = 0; i < route.getNumGeometries(); i++) {
            final Coordinate[] points = route.getGeometryN(i).getCoordinates();
            double anchor = points[0].getZ();
            for (Coordinate point : points) {
                final double z = point.getZ();
                if (Double.isNaN(z)) return null;
                final double change = z - anchor;
                if (change >= VERTICAL_THRESHOLD_M) { climb += change; anchor = z; }
                else if (change <= -VERTICAL_THRESHOLD_M) { descent -= change; anchor = z; }
            }
        }
        return new Vertical(climb, descent);
    }

    private static boolean numberOrNull(JsonNode value) {
        return value == null || value.isNull() || value.isNumber();
    }

    // The coordinate class sets the stored dimensions: XY, XYZ, XYM or XYZM.
    private static Coordinate coordinate(double x, double y, double z, double m) {
        final boolean hasZ = !Double.isNaN(z);
        final boolean hasM = !Double.isNaN(m);
        if (hasZ && hasM) return new CoordinateXYZM(x, y, z, m);
        if (hasZ) return new Coordinate(x, y, z);
        if (hasM) return new CoordinateXYM(x, y, m);
        return new CoordinateXY(x, y);
    }

    private static double haversine(Coordinate a, Coordinate b) {
        final double lat1 = Math.toRadians(a.getY());
        final double lat2 = Math.toRadians(b.getY());
        final double dLat = lat2 - lat1;
        final double dLon = Math.toRadians(b.getX() - a.getX());
        final double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h));
    }
}
