import {requestJson, SERVER_UNAVAILABLE} from "./requestJson.mjs";

export async function uploadTripImage(file, fetcher = fetch) {
  const intent = await requestJson("/api/images/upload-intents", {
    method: "POST", credentials: "include", headers: {"Content-Type": "application/json"},
    body: JSON.stringify({filename: file.name, contentType: file.type, size: file.size}),
  }, fetcher);
  let response;
  try {
    response = await fetcher(intent.uploadUrl, {method: "PUT", headers: {
      "Content-Type": intent.contentType, "Cache-Control": "public, max-age=31536000, immutable",
    }, body: file});
  } catch {
    throw new Error(SERVER_UNAVAILABLE);
  }
  if (!response.ok) throw new Error("Photo upload failed. Please try again.");
  return requestJson(`/api/images/${intent.id}/complete`, {
    method: "POST", credentials: "include", headers: {"Content-Type": "application/json"},
  }, fetcher);
}

export function getTripImages(id, fetcher = fetch) {
  return requestJson(`/api/trips/${id}/images`, {cache: "no-store"}, fetcher);
}
