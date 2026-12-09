import Image from "next/image";
import Link from "next/link";
import { notFound } from "next/navigation";
import { CalendarDays, MapPin } from "lucide-react";
import Map from "@/components/Map";
import ErrorMessage from "@/components/ErrorMessage";
import TripBody from "@/components/TripBody";
import TripAuthorControls from "@/components/TripAuthorControls";
import {getCurrentUser} from "@/lib/auth";
import { getTrip, tripRouteCollection } from "@/lib/getTrip.mjs";
import { PublicNotFoundError } from "@/lib/publicApi.mjs";
import { getPublicJson } from "@/lib/publicApi.mjs";
import { metaDescription, siteUrl, tripJsonLd } from "@/lib/site.mjs";
import { cache } from "react";

// One API call per request, shared by generateMetadata and the page.
const loadTrip = cache((id) => getTrip(id));

export async function generateMetadata({ params }) {
  const { id } = await params;
  if (!/^[1-9]\d*$/.test(id)) return {};
  let trip;
  try {
    trip = await loadTrip(id);
  } catch {
    return { title: "Trip" };
  }
  const description = metaDescription(trip.desc) || `${trip.title}: a trip report from ${trip.locationName}.`;
  return {
    title: trip.title,
    description,
    alternates: { canonical: `/trips/${trip.id}` },
    openGraph: {
      type: "article",
      title: trip.title,
      description,
      url: `/trips/${trip.id}`,
      publishedTime: trip.datePosted || trip.dateOfTrip,
      modifiedTime: trip.dateUpdated || undefined,
      authors: trip.authorName ? [trip.authorName] : undefined,
      // Without a cover photo, the site-wide preview image from the root layout is used.
      ...(trip.imageURL && { images: [{ url: trip.imageURL, alt: trip.title }] }),
    },
  };
}

function inlinePhotoIds(node, result = new Set()) {
  if (node?.type === "image") result.add(node.imageId);
  for (const child of node?.children || []) inlinePhotoIds(child, result);
  return result;
}

export default async function TripDetail({ params }) {
  const { id } = await params;
  if (!/^[1-9]\d*$/.test(id)) notFound();

  let trip, images;
  try {
    [trip, images] = await Promise.all([loadTrip(id), getPublicJson(`trips/${id}/images`)]);
  } catch (error) {
    if (error instanceof PublicNotFoundError) notFound();
    return <ErrorMessage message="Unable to load this trip. Please try again shortly." />;
  }

  const route = tripRouteCollection(trip);
  const tripDate = new Date(`${trip.dateOfTrip}T00:00:00`).toLocaleDateString("en-US", {
    month: "long", day: "numeric", year: "numeric",
  });
  const companions = trip.companionNames ?? [];
  const user = await getCurrentUser();
  const cover = images.find((image) => image.url === trip.imageURL);
  const inlineIds = inlinePhotoIds(trip.body?.root);
  // Climb and descent are missing when the GPX had no elevation.
  const stats = trip.routeStats ?? {};
  const routeStats = [
    Number.isFinite(stats.distance) && { label: "Distance", value: `${stats.distance.toFixed(1)} mi` },
    Number.isFinite(stats.climb) && { label: "Climb", value: `${Math.round(stats.climb).toLocaleString("en-US")} ft` },
    Number.isFinite(stats.descent) && { label: "Descent", value: `${Math.round(stats.descent).toLocaleString("en-US")} ft` },
  ].filter(Boolean);
  const extraPhotos = images.filter((image) => image.id !== cover?.id && !inlineIds.has(image.id));

  return (
    <article className="w-full max-w-5xl mx-auto bg-background p-5 md:p-10 shadow-lg">
      {/* Structured data for search engines; a data block, so the CSP does not run it. */}
      <script type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: tripJsonLd(trip, `${siteUrl()}/trips/${trip.id}`) }} />
      <header className="border-b-2 border-black pb-8">
        <Link href="/trips" className="font-anon text-sm font-bold hover:underline">← All trips</Link>
        <p className="mt-8 font-anon text-sm font-bold uppercase tracking-widest text-amber-700">Trip report</p>
        <h1 className="mt-2 font-anon text-4xl sm:text-5xl md:text-6xl font-black leading-tight [overflow-wrap:anywhere]">
          {trip.title}
        </h1>

        <div className="mt-6 flex flex-wrap gap-3">
          <p className="flex items-center gap-2 rounded-full border border-black/30 bg-white px-4 py-2 font-medium">
            <MapPin size={18} aria-hidden="true" />
            {trip.locationName}, {trip.stateCountry}
          </p>
          <time dateTime={trip.dateOfTrip} className="flex items-center gap-2 rounded-full border border-black/30 bg-white px-4 py-2 font-medium">
            <CalendarDays size={18} aria-hidden="true" />
            {tripDate}
          </time>
        </div>

        <div className="mt-7 border-l-4 border-amber-500 bg-white p-5">
          <div className="flex flex-col gap-5 sm:flex-row sm:gap-10">
            <div>
              <p className="text-sm text-gray-600">Written by</p>
              <p className="mt-1 text-lg font-bold">{trip.authorName}</p>
            </div>
            {companions.length > 0 && <div>
              <p className="text-sm text-gray-600">With</p>
              <p className="mt-1 text-lg font-bold">{companions.join(", ")}</p>
            </div>}
          </div>
          {routeStats.length > 0 && <div className="mt-5 flex flex-wrap gap-x-10 gap-y-5 border-t border-black/10 pt-5">
            {routeStats.map(({ label, value }) => <div key={label}>
              <p className="text-sm text-gray-600">{label}</p>
              <p className="mt-1 text-lg font-bold">{value}</p>
            </div>)}
          </div>}
        </div>
      </header>

      {user?.username === trip.authorUsername && <TripAuthorControls id={trip.id} />}

      {trip.imageURL && <figure className="my-7">
        <Image src={trip.imageURL} alt={cover?.caption || `${trip.title} cover image`}
          width={1200} height={600} className="w-full h-auto rounded-lg hover:outline-4 hover:outline-border-btn" />
        {cover?.caption && <figcaption className="mt-2 text-center text-sm text-gray-600">{cover.caption}</figcaption>}
      </figure>}

      {route ? (
        <section aria-label="Trip route" className="my-7">
          <h2 className="font-bold text-2xl mb-4">Route</h2>
          <Map routeData={route} fitRoute />
        </section>
      ) : (
        <p className="my-7">No route available for this trip.</p>
      )}

      <TripBody body={trip.body} description={trip.desc} images={images} />
      {extraPhotos.length > 0 &&
        <section aria-label="Trip photos" className="my-7"><h2 className="mb-4 text-2xl font-bold">More photos</h2>
          <div className="grid gap-5 sm:grid-cols-2">{extraPhotos.map((image) =>
            <figure key={image.id}><Image src={image.url} alt={image.caption || "Trip photo"} width={800} height={600}
              className="w-full rounded-lg hover:outline-4 hover:outline-border-btn" />{image.caption && <figcaption className="mt-2 text-center text-sm">{image.caption}</figcaption>}</figure>)}</div>
        </section>}
    </article>
  );
}
