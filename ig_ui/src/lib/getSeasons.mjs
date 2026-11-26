import { getPublicJson } from "./publicApi.mjs";

export async function getSeasons() {
  return getPublicJson("seasons");
}
