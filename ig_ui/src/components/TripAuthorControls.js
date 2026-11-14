"use client";

import Link from "next/link";
import {useState} from "react";
import {deleteTrip} from "@/lib/tripEdit.mjs";

export default function TripAuthorControls({id}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function remove() {
    if (!window.confirm("Delete this trip permanently?")) return;
    setBusy(true);
    setError("");
    try {
      await deleteTrip(id);
      window.location.assign("/trips");
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return <div className="mt-6 flex flex-wrap items-center gap-3">
    <Link href={`/trips/${id}/edit`} className="btn">Edit trip</Link>
    <button type="button" onClick={remove} disabled={busy} className="btn disabled:opacity-50">
      {busy ? "Deleting..." : "Delete trip"}
    </button>
    {error && <p role="alert" className="w-full text-red-700">{error}</p>}
  </div>;
}
