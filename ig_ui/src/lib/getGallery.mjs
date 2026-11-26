import { getPublicJson } from "./publicApi.mjs";

export function getGallery({ page = 0, locationId, seasonId, sort = "newest" } = {}, fetcher = fetch) {
    const params = new URLSearchParams({ page, size: 24, sort });
    if (locationId) params.set("locationId", locationId);
    if (seasonId) params.set("seasonId", seasonId);
    return getPublicJson(`images?${params}`, fetcher);
}
