import {requestJson} from "./requestJson.mjs";

export async function createTrip({title, dateOfTrip, locationId, newLocation = null, participantIds = [], body, route = null,
  coverImageId, images},
  fetcher = fetch) {
  return requestJson("/api/trips", {
    method: "POST", credentials: "include", headers: {"Content-Type": "application/json"},
    body: JSON.stringify({title, dateOfTrip, locationId: newLocation ? null : Number(locationId),
      newLocation: newLocation ? {name: newLocation.name, country: newLocation.country,
        state: newLocation.country === "US" ? newLocation.state : null} : null,
      participantIds, body, route, ...(images === undefined ? {} : {coverImageId, images})}),
  }, fetcher);
}

// Must match RouteGeometry.MAX_POINTS in the API.
export const MAX_ROUTE_POINTS = 50000;

// One line per GPX track segment (or per route, for files with no tracks). Each point is
// [lon, lat, elevation in metres or null, time in epoch seconds or null].
export function parseGpx(xml) {
  const doc = new DOMParser().parseFromString(xml, "application/xml");
  if (doc.getElementsByTagName("parsererror").length || doc.documentElement?.localName !== "gpx") {
    throw new Error("Choose a valid GPX file.");
  }
  const childrenNamed = (parent, name) => [...parent.getElementsByTagNameNS("*", name)];
  let segments = childrenNamed(doc, "trkseg").map((segment) => childrenNamed(segment, "trkpt"));
  if (!segments.some((points) => points.length)) segments = childrenNamed(doc, "rte").map((rte) => childrenNamed(rte, "rtept"));
  // A one-point segment (a stray fix after a pause) can't be drawn as a line.
  segments = segments.filter((points) => points.length >= 2);
  const total = segments.reduce((sum, points) => sum + points.length, 0);
  if (!total) throw new Error("The GPX file has no route with at least 2 points.");
  if (total > MAX_ROUTE_POINTS) {
    throw new Error(`The GPX route has ${total.toLocaleString("en-US")} points; the limit is ${MAX_ROUTE_POINTS.toLocaleString("en-US")}.`);
  }
  const coordinates = segments.map((points) => points.map((point) => {
    const lon = Number(point.getAttribute("lon"));
    const lat = Number(point.getAttribute("lat"));
    if (!Number.isFinite(lon) || !Number.isFinite(lat) || Math.abs(lon) > 180 || Math.abs(lat) > 90
        || point.getAttribute("lon") === null || point.getAttribute("lat") === null) {
      throw new Error("The GPX route has invalid coordinates.");
    }
    return [lon, lat, gpxElevation(point), gpxTime(point)];
  }));
  return {type: "MultiLineString", coordinates};
}

function childText(point, name) {
  const child = [...point.children].find((node) => node.localName === name);
  return child ? child.textContent.trim() : "";
}

function gpxElevation(point) {
  const text = childText(point, "ele");
  const value = text === "" ? NaN : Number(text);
  return Number.isFinite(value) ? value : null;
}

function gpxTime(point) {
  const ms = Date.parse(childText(point, "time"));
  return Number.isFinite(ms) ? ms / 1000 : null;
}
