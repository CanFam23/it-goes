import { getPublicJson } from "./publicApi.mjs";

/** The people shown on the About page. */
export async function getPeople() {
  return getPublicJson("people");
}
