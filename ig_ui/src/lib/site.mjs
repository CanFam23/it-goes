// Site-wide values for page metadata, link previews, robots.txt, and the sitemap.
import { getPublicJson } from "./publicApi.mjs";

export const SITE_NAME = "It Goes";
export const SITE_DESCRIPTION =
  "A ski blog following backcountry tours, lines, and powder days, with trip reports, photos, and maps of every route.";
// Read at request time on the server; production sets it to https://$DOMAIN (deploy/docker-compose.yml).
export function siteUrl() {
  return (process.env.SITE_URL || "http://localhost:3000").replace(/\/+$/, "");
}

// Search engines show about 155 characters. Collapses whitespace and cuts at a word boundary.
export function metaDescription(text, max = 155) {
  const clean = String(text ?? "").replace(/\s+/g, " ").trim();
  if (clean.length <= max) return clean;
  const cut = clean.slice(0, max - 1);
  const lastSpace = cut.lastIndexOf(" ");
  return `${(lastSpace > max / 2 ? cut.slice(0, lastSpace) : cut).replace(/[\s.,;:!?-]+$/, "")}…`;
}

// Every trip summary, newest first. The API caps page size at 5, so this walks the pages.
export async function getAllTripSummaries(fetcher = fetch, pageSize = 5) {
  const trips = [];
  for (let page = 0; ; page++) {
    const data = await getPublicJson(`trips?page=${page}&size=${pageSize}`, fetcher);
    trips.push(...(data.trips ?? []));
    if (page + 1 >= (data.numPages ?? 0) || (data.trips ?? []).length === 0) return trips;
  }
}

// Structured data for a trip page (schema.org BlogPosting), as a string safe to put in a <script>.
export function tripJsonLd(trip, url) {
  const data = {
    "@context": "https://schema.org",
    "@type": "BlogPosting",
    headline: trip.title,
    description: metaDescription(trip.desc) || undefined,
    datePublished: trip.datePosted || trip.dateOfTrip,
    dateModified: trip.dateUpdated || trip.datePosted || trip.dateOfTrip,
    author: trip.authorName ? { "@type": "Person", name: trip.authorName } : undefined,
    image: trip.imageURL || undefined,
    url,
    mainEntityOfPage: url,
    contentLocation: trip.locationName
      ? { "@type": "Place", name: [trip.locationName, trip.stateCountry].filter(Boolean).join(", ") }
      : undefined,
    publisher: { "@type": "Organization", name: SITE_NAME },
  };
  // "<" is escaped so a title like "</script>" can't end the tag early.
  return JSON.stringify(data).replace(/</g, "\\u003c");
}
