package com.it_goes.api.jpa.repo;

import com.it_goes.api.jpa.model.Trip;
import com.it_goes.api.jpa.projection.GeoJsonDistanceElevation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface TripRepository extends JpaRepository<Trip, Long> {
    @Query("select t from Trip t order by t.dateOfTrip desc, t.id desc")
    Page<Trip> findAllByOrderByDateOfTripDesc(Pageable pageable);

    @Query("select t from Trip t where t.season.id = :seasonId order by t.dateOfTrip desc, t.id desc")
    Page<Trip> findBySeasonIdOrderByDateOfTripDesc(@Param("seasonId") Long seasonId, Pageable pageable);

    @Query("select t from Trip t where t.season.id = :seasonId")
    List<Trip> findAllBySeasonId(@Param("seasonId") Long seasonId);

    /**
     * The full route of one trip as a GeoJSON MultiLineString, one line per GPX segment. Mapping
     * {@link Trip#getRoute()} to JSON would lose time, since GeoJSON has no measure, so this lists
     * every point as {@code [x, y, z, m]}: longitude, latitude, elevation in metres and time in epoch
     * seconds, with z and m null when the route has none.
     * <pre>
     *     {@code
     *     {"type":"MultiLineString","coordinates":[[[-111.385719,45.309258,2448.25,1748713265],...],...]}
     *     }
     * </pre>
     * @param tripId ID of trip to search for
     * @return The route JSON, or empty when the trip has no route.
     */
    @Query(value = """
            SELECT json_build_object(
                'type', 'MultiLineString',
                'coordinates', json_agg(segment.points ORDER BY segment.n)
            )
            FROM (
                SELECT pt.path[1] AS n,
                       json_agg(json_build_array(ST_X(pt.geom), ST_Y(pt.geom), ST_Z(pt.geom), ST_M(pt.geom))
                                ORDER BY pt.path[2]) AS points
                FROM trip
                CROSS JOIN LATERAL ST_DumpPoints(ST_Multi(trip.route)) AS pt
                WHERE trip.id = :tripId
                GROUP BY pt.path[1]
            ) AS segment
            HAVING count(*) > 0
            """, nativeQuery = true)
    Optional<String> getTripRoute(@Param("tripId") long tripId);

    /**
     * The simplified overview line (GeoJSON, coordinates rounded to 5 decimals, about 1 m) and the
     * precomputed numbers of every trip that has a route, for the all-trips map.
     */
    @Query(value = """
            SELECT trip.id AS trip_id,
                   ST_AsGeoJSON(trip.route_overview, 5) AS geojson,
                   trip.route_distance_m AS distance_m,
                   trip.route_climb_m AS climb_m,
                   trip.route_descent_m AS descent_m
            FROM trip
            WHERE trip.route_overview IS NOT NULL
            """, nativeQuery = true)
    List<GeoJsonDistanceElevation> getAllTripRoutes();
}
