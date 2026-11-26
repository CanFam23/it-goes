import { getPublicJson } from "./publicApi.mjs";

export async function getDaysSkied(route, year) {
  if (route !== "getDaysSkied" && route !== "getDaysSkiedLocation") {
    throw new Error("Invalid statistics route.");
  }
  const path = year != null
    ? `${route}?year=${encodeURIComponent(year)}`
    : route;
  return getPublicJson(path);
}
