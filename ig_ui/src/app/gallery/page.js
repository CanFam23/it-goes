import Image from "next/image";
import Link from "next/link";
import ErrorMessage from "@/components/ErrorMessage";
import { getGallery } from "@/lib/getGallery.mjs";
import { getPublicJson } from "@/lib/publicApi.mjs";
import { getSeasons } from "@/lib/getSeasons.mjs";

export const metadata = { title: "Gallery" };

function makeHref(page, locationId, seasonId, sort) {
    const qp = new URLSearchParams({ page: String(page) });
    if (locationId) qp.set("locationId", String(locationId));
    if (seasonId) qp.set("seasonId", String(seasonId));
    if (sort && sort !== "newest") qp.set("sort", sort);
    return `/gallery?${qp}`;
}

export default async function GalleryPage({ searchParams }) {
    const sp = await searchParams;
    const page = sp.page ? Number(sp.page) : 0;
    const locationId = sp.locationId ? Number(sp.locationId) : undefined;
    const seasonId = sp.seasonId ? Number(sp.seasonId) : undefined;
    const sort = sp.sort === "oldest" ? "oldest" : "newest";

    let gallery, locations, seasons;
    try {
        [gallery, locations, seasons] = await Promise.all([
            getGallery({ page, locationId, seasonId, sort }),
            getPublicJson("locations"),
            getSeasons(),
        ]);
    } catch {
        return <ErrorMessage message="Unable to load gallery. Please try again shortly." />;
    }

    const { images, numPages } = gallery;
    const isFirst = page <= 0;
    const isLast = page + 1 >= numPages;

    return (
        <section className="w-full max-w-7xl mx-auto p-4">
            <h1 className="font-anon text-3xl font-black mb-6">Gallery</h1>

            <form method="GET" action="/gallery" className="mb-6 flex flex-wrap items-center gap-2">
                <label htmlFor="location-filter" className="font-medium">Location:</label>
                <select
                    id="location-filter"
                    name="locationId"
                    defaultValue={locationId ?? ""}
                    className="btn"
                >
                    <option value="">All locations</option>
                    {locations.map((loc) => (
                        <option key={loc.id} value={loc.id}>{loc.name}</option>
                    ))}
                </select>
                <label htmlFor="season-filter" className="font-medium ml-2">Season:</label>
                <select
                    id="season-filter"
                    name="seasonId"
                    defaultValue={seasonId ?? ""}
                    className="btn"
                >
                    <option value="">All time</option>
                    {seasons.map((s) => (
                        <option key={s.id} value={s.id}>{s.label}</option>
                    ))}
                </select>
                <label htmlFor="sort-select" className="font-medium ml-2">Sort:</label>
                <select
                    id="sort-select"
                    name="sort"
                    defaultValue={sort}
                    className="btn"
                >
                    <option value="newest">Newest first</option>
                    <option value="oldest">Oldest first</option>
                </select>
                <button type="submit" className="btn">Apply</button>
            </form>

            {images.length === 0 ? (
                <p className="text-gray-600">No photos found.</p>
            ) : (
                <div className="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-4">
                    {images.map((img) => (
                        <Link key={img.id} href={`/trips/${img.tripId}`} className="group">
                            <figure>
                                <div className="relative overflow-hidden rounded-lg">
                                    <Image
                                        src={img.url}
                                        alt={img.caption || `Photo from ${img.tripTitle}`}
                                        width={400}
                                        height={300}
                                        className="w-full h-48 object-cover transition-transform duration-200 group-hover:scale-105"
                                    />
                                    <div className="absolute inset-0 flex items-center justify-center bg-black/40 opacity-0 group-hover:opacity-100 transition-opacity duration-200">
                                        <span className="text-white font-bold text-sm">View trip</span>
                                    </div>
                                </div>
                                {img.caption && (
                                    <figcaption className="mt-1 text-sm text-gray-600 truncate">
                                        {img.caption}
                                    </figcaption>
                                )}
                            </figure>
                        </Link>
                    ))}
                </div>
            )}

            {numPages > 1 && (
                <nav aria-label="Pagination" className="flex items-center justify-center gap-2 mt-8">
                    <Link
                        href={isFirst ? "#" : makeHref(0, locationId, seasonId, sort)}
                        aria-disabled={isFirst}
                        className={`btn text-sm text-nowrap ${isFirst ? "cursor-not-allowed opacity-50" : "hover:bg-gray-50"}`}
                        tabIndex={isFirst ? -1 : 0}
                    >
                        « First
                    </Link>
                    <Link
                        href={isFirst ? "#" : makeHref(page - 1, locationId, seasonId, sort)}
                        aria-disabled={isFirst}
                        className={`btn text-sm text-nowrap ${isFirst ? "cursor-not-allowed opacity-50" : "hover:bg-gray-50"}`}
                        tabIndex={isFirst ? -1 : 0}
                    >
                        ‹ Prev
                    </Link>
                    <span className="btn text-sm active-page">{page + 1} / {numPages}</span>
                    <Link
                        href={isLast ? "#" : makeHref(page + 1, locationId, seasonId, sort)}
                        aria-disabled={isLast}
                        className={`btn text-sm text-nowrap ${isLast ? "cursor-not-allowed opacity-50" : "hover:bg-gray-50"}`}
                        tabIndex={isLast ? -1 : 0}
                    >
                        Next ›
                    </Link>
                    <Link
                        href={isLast ? "#" : makeHref(numPages - 1, locationId, seasonId, sort)}
                        aria-disabled={isLast}
                        className={`btn text-sm text-nowrap ${isLast ? "cursor-not-allowed opacity-50" : "hover:bg-gray-50"}`}
                        tabIndex={isLast ? -1 : 0}
                    >
                        Last »
                    </Link>
                </nav>
            )}
        </section>
    );
}
