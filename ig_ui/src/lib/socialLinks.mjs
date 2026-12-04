import { requestJson } from "./requestJson.mjs";
import { uploadTripImage } from "./tripImages.mjs";

export const PLATFORMS = [
  { value: "INSTAGRAM", label: "Instagram", example: "https://www.instagram.com/yourname" },
  { value: "TIKTOK", label: "TikTok", example: "https://www.tiktok.com/@yourname" },
  { value: "YOUTUBE", label: "YouTube", example: "https://www.youtube.com/@yourname" },
];

export const platformLabel = (value) => PLATFORMS.find((p) => p.value === value)?.label ?? value;

/** One {handle, url} pair per platform, blank where the user has no link. */
export function formFromLinks(links = []) {
  return Object.fromEntries(PLATFORMS.map(({ value }) => {
    const link = links.find((l) => l.platform === value);
    return [value, { handle: link?.handle ?? "", url: link?.url ?? "" }];
  }));
}

/** Platforms with both fields blank are left out, which removes that link. */
export function linksFromForm(form) {
  return PLATFORMS.flatMap(({ value }) => {
    const handle = form[value]?.handle?.trim() ?? "";
    const url = form[value]?.url?.trim() ?? "";
    return handle || url ? [{ platform: value, handle, url }] : [];
  });
}

export function loadProfile(fetcher = fetch) {
  return requestJson("/api/me/profile", { credentials: "include", cache: "no-store" }, fetcher);
}

export function saveProfileLinks(form, fetcher = fetch) {
  return requestJson("/api/me/profile", {
    method: "PATCH", credentials: "include", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ links: linksFromForm(form) }),
  }, fetcher);
}

/**
 * Uploads the file through the photo upload flow, then makes it the profile photo. If either step fails,
 * the previous photo stays.
 */
export async function uploadProfilePhoto(file, fetcher = fetch) {
  const image = await uploadTripImage(file, fetcher);
  return requestJson("/api/me/profile/photo", {
    method: "PUT", credentials: "include", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ imageId: image.id }),
  }, fetcher);
}
