"use client";

import {useEffect, useRef, useState} from "react";
import {useRouter} from "next/navigation";
import {ChevronDown} from "lucide-react";
import {requestJson} from "@/lib/requestJson.mjs";
import {createTrip, parseGpx} from "@/lib/tripCreate.mjs";
import {editableBody, updateTrip} from "@/lib/tripEdit.mjs";
import TripEditor from "@/components/TripEditor";
import {uploadTripImage} from "@/lib/tripImages.mjs";
import Image from "next/image";
import {localDateString} from "@/lib/localDate.mjs";

const fieldClass = "rounded border-2 border-black bg-white p-2 transition-colors hover:border-border-btn focus:border-border-btn focus:outline-none focus:ring-2 focus:ring-border-btn/30";
const selectClass = "w-full appearance-none rounded-lg border-2 border-black bg-white px-3 py-2 pr-10 transition-colors hover:border-border-btn focus:border-border-btn focus:outline-none focus:ring-2 focus:ring-border-btn/30 disabled:opacity-50";

export default function TripCreateForm({initialTrip = null, initialImages = []}) {
  const router = useRouter();
  const editing = initialTrip !== null;
  const [title, setTitle] = useState(initialTrip?.title || "");
  const [dateOfTrip, setDate] = useState(initialTrip?.dateOfTrip || "");
  const [locationId, setLocation] = useState(initialTrip?.locationId?.toString() || "");
  const [newLocation, setNewLocation] = useState(false);
  const [locationDraft, setLocationDraft] = useState({name: "", country: "", state: ""});
  const [participantIds, setParticipants] = useState(initialTrip?.participantIds || []);
  const [body, setBody] = useState(initialTrip ? editableBody(initialTrip) : null);
  const [route, setRoute] = useState(null);
  const [removeRoute, setRemoveRoute] = useState(false);
  const [routeFileName, setRouteFileName] = useState("");
  const routeInput = useRef(null);
  const [locations, setLocations] = useState(null);
  const [locationOptions, setLocationOptions] = useState(null);
  const [people, setPeople] = useState(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [images, setImages] = useState(initialImages);
  const [coverImageId, setCoverImageId] = useState(initialImages.find((image) => image.url === initialTrip?.imageURL)?.id ?? null);
  const [imageTouched, setImageTouched] = useState(false);

  async function addImages(event) {
    const files = [...(event.target.files || [])];
    event.target.value = "";
    if (!files.length) return;
    setUploading(true);
    setError("");
    try {
      for (const file of files) {
        const image = await uploadTripImage(file);
        setImages((current) => [...current, image]);
        setCoverImageId((current) => current ?? image.id);
        setImageTouched(true);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setUploading(false);
    }
  }

  function changeCaption(id, caption) {
    setImages((current) => current.map((image) => image.id === id ? {...image, caption} : image));
    setImageTouched(true);
  }

  function removeImage(id) {
    setImages((current) => current.filter((image) => image.id !== id));
    setCoverImageId((current) => current === id ? null : current);
    setImageTouched(true);
  }

  async function loadOptions() {
    setLoading(true);
    setError("");
    try {
      const [places, options, users] = await Promise.all([
        requestJson("/api/locations", {cache: "no-store"}),
        requestJson("/api/locations/options", {cache: "no-store"}),
        requestJson("/api/users/options", {credentials: "include", cache: "no-store"}),
      ]);
      setLocations(places);
      setLocationOptions(options);
      setPeople(users);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadOptions();
  }, []);

  function toggleParticipant(id) {
    setParticipants((current) => current.includes(id) ? current.filter((value) => value !== id) : [...current, id]);
  }

  function changeLocationDraft(event) {
    const {name, value} = event.target;
    setLocationDraft((current) => ({...current, [name]: value,
      ...(name === "country" && value !== "US" ? {state: ""} : {})}));
  }

  async function selectRoute(event) {
    setError("");
    const file = event.target.files?.[0];
    if (!file) {setRoute(null); setRouteFileName(""); return;}
    try {setRoute(parseGpx(await file.text())); setRouteFileName(file.name); setRemoveRoute(false);}
    catch (err) {setRoute(null); setRouteFileName(""); event.target.value = ""; setError(err.message);}
  }

  async function submit(event) {
    event.preventDefault();
    if (uploading) return;
    setBusy(true);
    setError("");
    try {
      const fields = {title, dateOfTrip, locationId,
        newLocation: newLocation ? locationDraft : null, participantIds, body, route};
      if (imageTouched || !editing) {
        fields.coverImageId = coverImageId;
        fields.images = images.map(({id, caption}) => ({id, caption: caption || ""}));
      }
      const trip = editing
        ? await updateTrip(initialTrip.id, {...fields, removeRoute})
        : await createTrip(fields);
      if (editing) {
        window.location.assign(`/trips/${trip.id}`);
        return;
      }
      router.push(`/trips/${trip.id}`);
      router.refresh();
    } catch (err) {
      setError(err.message);
      setBusy(false);
    }
  }

  return <div className="mx-auto w-full max-w-4xl bg-background p-5 shadow-lg">
    {loading ? <p>Loading trip form...</p> : locations === null || locationOptions === null || people === null ?
      <button type="button" className="btn" onClick={loadOptions}>Retry loading form</button> :
      <form onSubmit={submit} className="flex flex-col gap-5">
      <label className="flex flex-col gap-1">Title
        <input required maxLength={255} value={title} onChange={(event) => setTitle(event.target.value)} className={fieldClass} />
      </label>
      <label className="flex flex-col gap-1">Trip date
        <input required type="date" max={localDateString()} value={dateOfTrip} onChange={(event) => setDate(event.target.value)} className={fieldClass} />
      </label>
      <label className="flex flex-col gap-1">Location
        <span className="relative">
          <select required={!newLocation} disabled={newLocation} value={locationId} onChange={(event) => setLocation(event.target.value)} className={selectClass}>
            <option value="">Choose a location</option>
            {locations.map((place) => <option key={place.id} value={place.id}>{place.name} ({place.state ? `${place.state}, ` : ""}{place.country})</option>)}
          </select>
          <ChevronDown aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 size-5 -translate-y-1/2" />
        </span>
      </label>
      <label className="flex items-center gap-2">
        <input type="checkbox" checked={newLocation} onChange={(event) => setNewLocation(event.target.checked)} className="accent-border-btn hover:ring-2 hover:ring-border-btn/30 focus:outline-none focus:ring-2 focus:ring-border-btn/30" /> Add a new location
      </label>
      {newLocation && <div className="flex flex-col gap-3 border-l-2 border-black pl-4">
        <label className="flex flex-col gap-1">Name
          <input name="name" value={locationDraft.name} onChange={changeLocationDraft} required maxLength={255} className={fieldClass} />
        </label>
        <label className="flex flex-col gap-1">Country
          <span className="relative">
            <select name="country" value={locationDraft.country} onChange={changeLocationDraft} required className={selectClass}>
              <option value="">Choose a country</option>
              {locationOptions.countries.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </select>
            <ChevronDown aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 size-5 -translate-y-1/2" />
          </span>
        </label>
        {locationDraft.country === "US" && <label className="flex flex-col gap-1">State
          <span className="relative">
            <select name="state" value={locationDraft.state} onChange={changeLocationDraft} required className={selectClass}>
              <option value="">Choose a state</option>
              {locationOptions.states.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
            </select>
            <ChevronDown aria-hidden="true" className="pointer-events-none absolute right-3 top-1/2 size-5 -translate-y-1/2" />
          </span>
        </label>}
      </div>}
      <fieldset className="flex flex-col gap-2"><legend>Who skied with you? (optional)</legend>
        {people.length ? people.map((person) => <label key={person.id} className="flex items-center gap-2">
          <input type="checkbox" checked={participantIds.includes(person.id)} onChange={() => toggleParticipant(person.id)} className="accent-border-btn hover:ring-2 hover:ring-border-btn/30 focus:outline-none focus:ring-2 focus:ring-border-btn/30" />{person.name}
        </label>) : <p>No other users available.</p>}
      </fieldset>
      <label className="flex flex-col gap-1">Route (optional GPX file)
        <span className="group relative flex flex-wrap items-center gap-3 rounded border-2 border-black bg-white p-2 transition-colors hover:border-border-btn focus-within:border-border-btn focus-within:ring-2 focus-within:ring-border-btn/30">
          <span aria-hidden="true" className="rounded border-2 border-black bg-background px-3 py-1 font-semibold transition-colors group-hover:border-border-btn group-focus-within:border-border-btn">{routeFileName ? "Change file" : "Choose file"}</span>
          <span aria-hidden="true" className="text-sm text-gray-600">{routeFileName || "No file chosen"}</span>
          <input ref={routeInput} type="file" accept=".gpx,application/gpx+xml" onChange={selectRoute} className="absolute inset-0 h-full w-full cursor-pointer opacity-0" />
        </span>
      </label>
      {editing && initialTrip.route && <label className="flex items-center gap-2">
        <input type="checkbox" checked={removeRoute} onChange={(event) => {
          setRemoveRoute(event.target.checked);
          if (event.target.checked) {
            setRoute(null); setRouteFileName("");
            if (routeInput.current) routeInput.current.value = "";
          }
        }} className="accent-border-btn" /> Remove existing route
      </label>}
      {editing && initialTrip.route && !removeRoute && !route && <p>Current route will be kept.</p>}
      <div className="rounded border-2 border-black bg-white p-4">
        <label className={`block font-bold ${uploading || busy ? "cursor-not-allowed" : "cursor-pointer"}`}>Trip photos
          <input type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={addImages}
            disabled={uploading || busy} className="mt-2 block w-full cursor-pointer file:cursor-pointer disabled:cursor-not-allowed disabled:file:cursor-not-allowed" />
        </label>
        <p className="mt-1 text-sm">JPEG, PNG, or WebP; up to 50 MB per photo. Upload photos before inserting them in the story.</p>
        {uploading && <p role="status" className="mt-2">Uploading photo...</p>}
        {images.map((image) => <div key={image.id} className="mt-4 flex flex-wrap gap-3 border-t pt-4">
          <Image src={image.url} width={128} height={96} alt={image.caption || "Selected trip photo"} className="h-24 w-32 rounded object-cover hover:outline-4 hover:outline-border-btn" />
          <div className="flex min-w-48 flex-1 flex-col gap-2">
            <label>Caption<input maxLength={500} value={image.caption || ""}
              onChange={(event) => changeCaption(image.id, event.target.value)} className={`${fieldClass} ml-2`} /></label>
            <label><input type="radio" name="coverImage" checked={coverImageId === image.id}
              onChange={() => {setCoverImageId(image.id); setImageTouched(true);}} /> Use as cover</label>
            <button type="button" onClick={() => removeImage(image.id)} className="self-start underline">Remove photo</button>
          </div>
        </div>)}
      </div>
      <div><p className="mb-1">Trip story</p><TripEditor onChange={setBody} images={images}
        initialBody={initialTrip ? editableBody(initialTrip) : null} /></div>
      <button type="submit" disabled={busy || uploading} className="btn self-start disabled:opacity-50">{busy ? "Saving..." : editing ? "Save trip" : "Publish trip"}</button>
    </form>}
    {error && <p role="alert" className="mt-4 text-red-700">{error}</p>}
  </div>;
}
