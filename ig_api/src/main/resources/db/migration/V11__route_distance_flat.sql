-- V9 measured existing routes with elevation included (geography length counts Z), while
-- RouteGeometry.distanceMeters measures flat, like new uploads. Recompute the old ones flat.
UPDATE trip
SET route_distance_m = ST_Length(ST_Force2D(route)::geography, false)
WHERE route IS NOT NULL;
