import Map from "@/components/Map";
import {getTripRoutes} from "@/lib/getTripRoutes";
import {getSeasons} from "@/lib/getSeasons.mjs";
import ErrorMessage from "@/components/ErrorMessage";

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

  if (!tripRoutes.features?.length) {
    return <p className="error-msg">No trip routes to show yet.</p>;
  }

  return (
    <div className="w-full">
      <form method="GET" action="/map" className="flex items-center gap-2 px-4 py-3 bg-background border-b border-gray-200">
        <label htmlFor="map-season-select" className="font-medium text-sm">Season:</label>
        <select
          id="map-season-select"
          name="seasonId"
          defaultValue={seasonId ?? ""}
          className="btn"
        >
          <option value="">All time</option>
          {seasons.map(s => (
            <option key={s.id} value={s.id}>{s.label}</option>
          ))}
        </select>
        <button type="submit" className="btn">Apply</button>
      </form>
      <div className="mt-4">
        <Map routeData={tripRoutes} />
      </div>
    </div>
  );
}
