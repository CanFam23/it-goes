import { getPublicJson } from "./publicApi.mjs";

/** The crew shown on the About page. */
export async function getPeople() {
  return getPublicJson("people");
}
