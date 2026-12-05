import {notFound, redirect} from "next/navigation";
import {getCurrentUser} from "@/lib/auth";
import {getTrip} from "@/lib/getTrip.mjs";
import {PublicNotFoundError} from "@/lib/publicApi.mjs";
import {getPublicJson} from "@/lib/publicApi.mjs";
import ErrorMessage from "@/components/ErrorMessage";
import Title from "@/components/Title";
import TripCreateForm from "@/components/TripCreateForm";

export const metadata = {title: "Edit trip", robots: { index: false }};

export default async function EditTripPage({params}) {
  const {id} = await params;
  if (!/^[1-9]\d*$/.test(id)) notFound();
  const user = await getCurrentUser();
  if (!user) redirect("/login");
  let trip, images;
  try { [trip, images] = await Promise.all([getTrip(id), getPublicJson(`trips/${id}/images`)]); }
  catch (error) {
    if (error instanceof PublicNotFoundError) notFound();
    return <ErrorMessage message="Unable to load this trip. Please try again shortly." />;
  }
  if (trip.authorUsername !== user.username) notFound();
  return <section className="w-full min-w-0"><Title title="Edit Trip" /><TripCreateForm initialTrip={trip} initialImages={images} /></section>;
}
