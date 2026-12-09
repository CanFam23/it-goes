-- V9's backfill simplified one-segment routes into plain LineStrings, but Trip#routeOverview is a
-- MultiLineString, so loading those trips failed. Wrap them; ST_Multi leaves MultiLineStrings alone.
UPDATE trip SET route_overview = ST_Multi(route_overview)
WHERE route_overview IS NOT NULL AND GeometryType(route_overview) NOT LIKE 'MULTILINESTRING%';

UPDATE trip SET route = ST_Multi(route)
WHERE route IS NOT NULL AND GeometryType(route) NOT LIKE 'MULTILINESTRING%';
