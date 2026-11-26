import { getPublicJson } from "./publicApi.mjs";

export async function getTripRoutes({ seasonId } = {}) {
  const params = new URLSearchParams();
  if (seasonId != null) params.set("seasonId", String(seasonId));
  const query = params.toString();
  return getPublicJson(query ? `trips/routes?${query}` : "trips/routes");
}
