import { getPublicJson } from "./publicApi.mjs";

export function getTrip(id, fetcher = fetch) {
  return getPublicJson(`trips/${encodeURIComponent(id)}`, fetcher);
}

const validPoint = (point) => Array.isArray(point) && point.length >= 2
  && point.slice(0, 2).every(Number.isFinite) && Math.abs(point[0]) <= 180 && Math.abs(point[1]) <= 90;
const validLine = (line) => Array.isArray(line) && line.length >= 2 && line.every(validPoint);

export function tripRouteCollection(trip) {
  const route = trip.route;
  const usable = route?.type === "MultiLineString"
    ? Array.isArray(route.coordinates) && route.coordinates.length > 0 && route.coordinates.every(validLine)
    : route?.type === "LineString" && validLine(route.coordinates);
  if (!usable) return null;
  return {
    type: "FeatureCollection",
    features: [{
      type: "Feature",
      properties: { id: trip.id, title: trip.title, date: trip.dateOfTrip,
        locationName: trip.locationName },
      geometry: route,
    }],
  };
}
