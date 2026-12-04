"use client";

import { useEffect, useState } from "react";
import Image from "next/image";
import { Link2 } from "lucide-react";
import SocialLinkList from "@/components/SocialLinkList";
import {
  PLATFORMS, formFromLinks, linksFromForm, loadProfile, saveProfileLinks, uploadProfilePhoto,
} from "@/lib/socialLinks.mjs";

export default function AboutCardSection({ name }) {
  const [form, setForm] = useState(null);
  const [showOnAbout, setShowOnAbout] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [error, setError] = useState("");
  const [saved, setSaved] = useState(false);
  const [saving, setSaving] = useState(false);
  const [photoUrl, setPhotoUrl] = useState(null);
  const [photoError, setPhotoError] = useState("");
  const [uploading, setUploading] = useState(false);

  useEffect(() => {
    let active = true;
    loadProfile()
      .then((profile) => {
        if (!active) return;
        setForm(formFromLinks(profile.links));
        setShowOnAbout(profile.showOnAbout);
        setPhotoUrl(profile.photoUrl);
      })
      .catch((err) => active && setLoadError(err.message));
    return () => { active = false; };
  }, []);

  function change(platform, field, value) {
    setForm((current) => ({ ...current, [platform]: { ...current[platform], [field]: value } }));
    setSaved(false);
  }

  async function save(event) {
    event.preventDefault();
    setError("");
    setSaved(false);
    setSaving(true);
    try {
      const profile = await saveProfileLinks(form);
      setForm(formFromLinks(profile.links));
      setShowOnAbout(profile.showOnAbout);
      setSaved(true);
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  async function changePhoto(event) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setPhotoError("");
    setUploading(true);
    try {
      // The old photo stays until the new one is uploaded and saved.
      const profile = await uploadProfilePhoto(file);
      setPhotoUrl(profile.photoUrl);
    } catch (err) {
      setPhotoError(err.message);
    } finally {
      setUploading(false);
    }
  }

  // Only complete https links preview; anything else would be rejected on save anyway.
  const preview = form
    ? linksFromForm(form).filter((link) => link.handle && /^https:\/\//i.test(link.url))
    : [];

  return (
    <section className="min-w-0 border-2 border-black bg-white p-5">
      <div className="flex items-center gap-3">
        <Link2 size={26} strokeWidth={1.7} />
        <div className="min-w-0">
          <h2 className="text-2xl font-black">Photo and Social Links</h2>
          <p className="text-sm leading-6">
            {showOnAbout
              ? "Shown on your card on the About page."
              : "Saved to your profile. You aren't listed on the About page."}
          </p>
        </div>
      </div>

      {loadError && <p className="mt-4 text-sm text-red-700" role="alert">{loadError}</p>}
      {!form && !loadError && <p className="mt-4 text-sm" role="status">Loading your links...</p>}

      {form && (
        <form className="mt-6 grid gap-6 lg:grid-cols-[1fr_16rem]" onSubmit={save}>
          <div className="flex min-w-0 flex-col gap-5">
            <div className="min-w-0">
              <label htmlFor="profile-photo" className="font-anon text-sm font-bold uppercase tracking-normal">
                Photo
              </label>
              <div className="mt-2 flex flex-wrap items-center gap-3">
                <input
                  id="profile-photo"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  onChange={changePhoto}
                  disabled={uploading}
                  className="min-w-0 max-w-full text-sm file:mr-3 file:cursor-pointer file:rounded-xl file:border-2
                    file:border-[var(--border-btn)] file:bg-[var(--background-btn)] file:px-[10px] file:py-[5px]
                    file:font-bold hover:file:border-black hover:file:bg-gray-100 disabled:opacity-50"
                />
                {uploading && <p className="text-sm" role="status">Uploading photo...</p>}
              </div>
              <p className="mt-1 text-sm">
                {photoUrl ? "Choose a new file to replace your photo." : "JPEG, PNG, or WebP, up to 50 MB."}
              </p>
              {photoError && <p className="mt-1 text-sm text-red-700" role="alert">{photoError}</p>}
            </div>
            {PLATFORMS.map(({ value, label, example }) => (
              <fieldset key={value} className="min-w-0">
                <legend className="font-anon text-sm font-bold uppercase tracking-normal">{label}</legend>
                <div className="mt-2 grid gap-2 sm:grid-cols-[12rem_1fr]">
                  <label className="sr-only" htmlFor={`${value}-handle`}>{label} name</label>
                  <input
                    id={`${value}-handle`}
                    value={form[value].handle}
                    onChange={(event) => change(value, "handle", event.target.value)}
                    placeholder="Name shown"
                    maxLength={100}
                    className="min-w-0 border-2 border-black bg-background p-2"
                  />
                  <label className="sr-only" htmlFor={`${value}-url`}>{label} link</label>
                  <input
                    id={`${value}-url`}
                    type="url"
                    value={form[value].url}
                    onChange={(event) => change(value, "url", event.target.value)}
                    placeholder={example}
                    maxLength={255}
                    className="min-w-0 border-2 border-black bg-background p-2"
                  />
                </div>
              </fieldset>
            ))}
            <p className="text-sm">Clear both fields to remove a link.</p>
            <div className="flex flex-wrap items-center gap-3">
              <button type="submit" disabled={saving} className="btn hover:cursor-pointer disabled:cursor-not-allowed disabled:opacity-50">
                {saving ? "Saving..." : "Save Links"}
              </button>
              {saved && <p className="text-sm" role="status">Links saved.</p>}
            </div>
            {error && <p className="text-sm text-red-700" role="alert">{error}</p>}
          </div>

          <div className="min-w-0 border-2 border-black bg-background p-4">
            <p className="font-anon text-sm font-bold uppercase tracking-normal">Preview</p>
            <div className="mt-3 flex flex-col gap-3">
              {/* Same 4:3 crop as the About card. */}
              {photoUrl ? (
                <Image
                  src={photoUrl}
                  alt="Your photo as shown on the About page"
                  width={240}
                  height={180}
                  className="w-full aspect-[4/3] object-cover shadow-md"
                />
              ) : (
                <div aria-hidden="true" className="w-full aspect-[4/3] bg-gray-200 shadow-md" />
              )}
              <h3 className="font-bold text-xl">{name}</h3>
              {preview.length
                ? <SocialLinkList name={name} links={preview} />
                : <p className="text-sm">No links yet.</p>}
            </div>
          </div>
        </form>
      )}
    </section>
  );
}
