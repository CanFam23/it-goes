import Trips from "@/components/Trips";
import Pagination from "@/components/Pagination";
import {getTrips} from "@/lib/getTrips";
import Title from "@/components/Title";
import DaysSkiedChart from "@/components/DaysSkiedChart";
import {getDaysSkied} from "@/lib/getDaysSkied";
import DaysSkiedTotal from "@/components/DaysSkiedTotal";
import ErrorMessage from "@/components/ErrorMessage";
import {getSeasons} from "@/lib/getSeasons.mjs";
import {redirect} from "next/navigation";
import {ChevronDown} from "lucide-react";

const selectClass = "appearance-none rounded-lg border-2 border-black bg-white px-2.5 py-1 pr-7 text-sm transition-colors hover:border-border-btn focus:border-border-btn focus:outline-none focus:ring-2 focus:ring-border-btn/30";

import {metadata} from "@/app/layout";

export function generateMetadata({ searchParams }) {
  return {
    title: "Recent Trips",
    description: metadata.description,
  };
}

export default async function Page({ searchParams }) {
  const searchParam = await searchParams;
  const pageSize = searchParam.pageSize ? Number(searchParam.pageSize) : 5;
  const page = searchParam.page ? Number(searchParam.page) : 0;
  const seasonId = searchParam.seasonId ? Number(searchParam.seasonId) : undefined;

  let seasons;
  try {
    seasons = await getSeasons();
  } catch {
    return <ErrorMessage message="Unable to load trips or stats. Please try again shortly." />;
  }

  // Default to most recent season when no selection is in the URL
  if (seasonId === undefined && seasons.length > 0) {
    const params = new URLSearchParams({ seasonId: String(seasons[0].id), pageSize: String(pageSize) });
    redirect(`/trips?${params}`);
  }

  const selectedSeason = seasons.find(s => s.id === seasonId);
  const statsYear = selectedSeason ? new Date(selectedSeason.startDate).getFullYear() : undefined;
  const statsHeading = selectedSeason ? `Stats for the ${selectedSeason.label} Season` : "All-Time Stats";

  let trips, totalPages, daysSkiedLocation, daysSkied;
  try {
    [{trips, totalPages}, daysSkiedLocation, daysSkied] = await Promise.all([
      getTrips({pageSize, pageNum: page, seasonId}),
      getDaysSkied("getDaysSkiedLocation", statsYear),
      getDaysSkied("getDaysSkied", statsYear),
    ]);
  } catch {
    return <ErrorMessage message="Unable to load trips or stats. Please try again shortly." />;
  }

  return (
    <section className="w-full">
      <Title title="Trips"/>

      <form method="GET" action="/trips" className="flex items-center gap-2 px-4 py-3 bg-background border-b border-gray-200">
        <label htmlFor="season-select" className="font-medium text-sm">Season:</label>
        <span className="relative">
          <select
            id="season-select"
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
        <input type="hidden" name="pageSize" value={pageSize} />
        <button type="submit" className="btn">Apply</button>
      </form>

      <div className="bg-background p-4 shadow-lg">
        <h3 className="font-black text-md md:text-xl lg:text-2xl mb-4">{statsHeading}</h3>
        <hr className="border-t border-black my-4"/>
        <DaysSkiedTotal daysSkiedData={daysSkied}/>
        <DaysSkiedChart plotData={daysSkiedLocation}/>
        <p className="text-center text-sm">A date counts once in the total; skiing two locations that day counts once at each location.</p>
      </div>

      <Trips trips={trips}/>

      <Pagination
        page={page}
        pageSize={pageSize}
        totalPages={totalPages ? totalPages : 0}
        basePath="/trips"
        extraParams={seasonId != null ? {seasonId: String(seasonId)} : {}}
      />
    </section>
  );
}
