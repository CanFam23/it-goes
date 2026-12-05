import { getAllTripSummaries, siteUrl } from "@/lib/site.mjs";

// Rendered per request, so new trips show up without a rebuild.
export const dynamic = "force-dynamic";

const PAGES = ["", "/trips", "/map", "/gallery", "/about"];

export default async function sitemap() {
  const base = siteUrl();
  let trips = [];
  try {
    trips = await getAllTripSummaries();
  } catch {
    // The API is down: still list the fixed pages rather than fail.
  }
  return [
    ...PAGES.map((path) => ({ url: `${base}${path}` })),
    ...trips.map((trip) => ({ url: `${base}/trips/${trip.id}`, lastModified: trip.dateOfTrip })),
  ];
}
