import Map from "@/components/Map";
import {getTripRoutes} from "@/lib/getTripRoutes";
import {getSeasons} from "@/lib/getSeasons.mjs";
import ErrorMessage from "@/components/ErrorMessage";
import {ChevronDown} from "lucide-react";

const selectClass = "appearance-none rounded-lg border-2 border-black bg-white px-2.5 py-1 pr-7 text-sm transition-colors hover:border-border-btn focus:border-border-btn focus:outline-none focus:ring-2 focus:ring-border-btn/30";

import {metadata} from "@/app/layout";

export function generateMetadata({ searchParams }) {
  return {
    title: "Map",
    description: metadata.description,
  };
}

export default async function page({ searchParams }) {
  const sp = await searchParams;
  const seasonId = sp.seasonId ? Number(sp.seasonId) : undefined;

  let tripRoutes, seasons;
  try {
    [tripRoutes, seasons] = await Promise.all([
      getTripRoutes({ seasonId }),
      getSeasons(),
    ]);
  } catch {
    return <ErrorMessage message="Unable to load trip routes. Please try again shortly." />;
  }

  return (
    <div className="w-full">
      <form method="GET" action="/map" className="flex items-center gap-2 px-4 py-3 bg-background border-b border-gray-200">
        <label htmlFor="map-season-select" className="font-medium text-sm">Season:</label>
        <span className="relative">
          <select
            id="map-season-select"
            name="seasonId"
            defaultValue={seasonId ?? ""}
            className={selectClass}
          >
            <option value="">All time</option>
            {seasons.map(s => (
              <option key={s.id} value={s.id}>{s.label}</option>
            ))}
          </select>
          <ChevronDown aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 size-4 -translate-y-1/2" />
        </span>
        <button type="submit" className="btn">Apply</button>
      </form>
      {tripRoutes.features?.length ? (
        <div className="mt-4">
          <Map routeData={tripRoutes} fitRoute colorBy={seasonId ? "trip" : "season"} seasons={seasons} />
        </div>
      ) : (
        // Keep the season picker above so a visitor can switch back.
        <p className="px-4 py-8 text-center text-gray-600">
          {seasonId ? "No trips with routes in this season yet." : "No trip routes to show yet."}
        </p>
      )}
    </div>
  );
}
