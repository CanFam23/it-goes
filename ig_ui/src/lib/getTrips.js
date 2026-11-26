import { getPublicJson } from "./publicApi.mjs";

export async function getTrips({
  pageSize = 3,
  pageNum = 0,
  seasonId,
} = {}) {
  const params = new URLSearchParams({
    page: String(pageNum),
    size: String(pageSize),
  });
  if (seasonId != null) params.set("seasonId", String(seasonId));
  const data = await getPublicJson(`trips?${params}`);
  return { trips: data.trips, totalPages: data.numPages };
}
