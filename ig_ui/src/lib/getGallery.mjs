import { getPublicJson } from "./publicApi.mjs";

export function getGallery({ page = 0, locationId, sort = "newest" } = {}, fetcher = fetch) {
    const params = new URLSearchParams({ page, size: 24, sort });
    if (locationId) params.set("locationId", locationId);
    return getPublicJson(`images?${params}`, fetcher);
}
