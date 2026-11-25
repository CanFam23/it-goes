import {requestJson, SERVER_UNAVAILABLE} from "./requestJson.mjs";

export function editableBody(trip) {
  if (trip.body?.root?.children) return trip.body;
  return {root: {type: "root", version: 1, format: "", indent: 0, direction: null,
    children: (trip.desc || "").split(/\r?\n/).map((text) => ({
      type: "paragraph", version: 1, format: "", indent: 0, direction: null,
      children: text ? [{type: "text", version: 1, text, format: 0, detail: 0, mode: "normal", style: ""}] : [],
    }))}};
}

export async function updateTrip(id, {title, dateOfTrip, locationId, newLocation = null,
  participantIds = [], body, route = null, removeRoute = false, coverImageId, images}, fetcher = fetch) {
  return requestJson(`/api/trips/${id}`, {
    method: "PATCH", credentials: "include", headers: {"Content-Type": "application/json"},
    body: JSON.stringify({title, dateOfTrip, locationId: newLocation ? null : Number(locationId),
      newLocation: newLocation ? {name: newLocation.name, country: newLocation.country,
        state: newLocation.country === "US" ? newLocation.state : null} : null,
      participantIds, body, route, removeRoute, ...(images === undefined ? {} : {coverImageId, images})}),
  }, fetcher);
}

export async function deleteTrip(id, fetcher = fetch) {
  let response;
  try {
    response = await fetcher(`/api/trips/${id}`, {method: "DELETE", credentials: "include"});
  } catch {
    throw new Error(SERVER_UNAVAILABLE);
  }
  if (response.status === 204) return;
  if (response.status >= 500) throw new Error(SERVER_UNAVAILABLE);
  let message;
  try { message = (await response.json()).message; } catch { /* use generic error */ }
  throw new Error(message || "Could not delete this trip.");
}
