import { getPublicJson } from "./publicApi.mjs";

const ROUTES = {
  total: "stats/days-skied",
  byLocation: "stats/days-skied/locations",
};

export async function getDaysSkied(kind, year) {
  const route = ROUTES[kind];
  if (!route) {
    throw new Error("Invalid statistics route.");
  }
  const path = year != null
    ? `${route}?year=${encodeURIComponent(year)}`
    : route;
  return getPublicJson(path);
}
