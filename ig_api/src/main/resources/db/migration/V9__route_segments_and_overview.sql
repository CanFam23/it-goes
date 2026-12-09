-- Routes keep each GPX track segment as its own line, so every route is now a MultiLineString.
UPDATE trip SET route = ST_Multi(route) WHERE route IS NOT NULL;

-- Derived from route when a trip is saved (Trip#setRoute), so the all-trips map reads a small,
-- simplified line and precomputed numbers instead of every full route.
ALTER TABLE trip
    ADD COLUMN route_overview   geometry,
    ADD COLUMN route_distance_m double precision,
    ADD COLUMN route_climb_m    double precision,
    ADD COLUMN route_descent_m  double precision;

-- Backfill existing routes. 0.00005 must match RouteGeometry.OVERVIEW_TOLERANCE_DEG, and the
-- spherical length matches RouteGeometry.distanceMeters. Climb and descent stay null: they are
-- filled in when a route is uploaded again.
UPDATE trip
SET route_overview   = ST_SimplifyPreserveTopology(ST_Force2D(route), 0.00005),
    route_distance_m = ST_Length(route::geography, false)
WHERE route IS NOT NULL;
