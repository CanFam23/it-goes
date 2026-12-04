import assert from "node:assert/strict";
import { test } from "node:test";
import { formFromLinks, linksFromForm, saveProfileLinks, uploadProfilePhoto } from "../src/lib/socialLinks.mjs";

const json = (body, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { "content-type": "application/json" },
});

test("the form has a blank entry for every platform the user has no link for", () => {
  const form = formFromLinks([{ platform: "TIKTOK", handle: "sweatskis", url: "https://www.tiktok.com/@a" }]);
  assert.deepEqual(form, {
    INSTAGRAM: { handle: "", url: "" },
    TIKTOK: { handle: "sweatskis", url: "https://www.tiktok.com/@a" },
    YOUTUBE: { handle: "", url: "" },
  });
});

test("blank platforms are dropped and filled ones are trimmed", () => {
  const links = linksFromForm({
    INSTAGRAM: { handle: " nick ", url: " https://www.instagram.com/nick " },
    TIKTOK: { handle: "  ", url: "" },
    YOUTUBE: { handle: "", url: "https://www.youtube.com/@nick" },
  });
  assert.deepEqual(links, [
    { platform: "INSTAGRAM", handle: "nick", url: "https://www.instagram.com/nick" },
    // Half-filled entries are still sent, so the API explains what's missing.
    { platform: "YOUTUBE", handle: "", url: "https://www.youtube.com/@nick" },
  ]);
});

test("saving sends every link in one PATCH and reports the API's message", async () => {
  let request;
  const saved = await saveProfileLinks(formFromLinks([]), async (url, options) => {
    request = { url, ...options };
    return json({ showOnAbout: true, links: [] });
  });
  assert.equal(request.url, "/api/me/profile");
  assert.equal(request.method, "PATCH");
  assert.equal(request.credentials, "include");
  assert.deepEqual(JSON.parse(request.body), { links: [] });
  assert.deepEqual(saved, { showOnAbout: true, links: [] });

  await assert.rejects(
    saveProfileLinks(formFromLinks([]), async () => json({ message: "Enter your TikTok name (1 to 100 characters)." }, 400)),
    /TikTok name/);
});

function photoFile() {
  const file = new Blob(["photo"], { type: "image/jpeg" });
  file.name = "me.jpg";
  return file;
}

test("a profile photo is uploaded, then set with the new image's id", async () => {
  const requests = [];
  const profile = await uploadProfilePhoto(photoFile(), async (url, options) => {
    requests.push({ url, ...options });
    if (url === "/api/images/upload-intents") return json({ id: 8, uploadUrl: "https://s3.example/upload", contentType: "image/jpeg" });
    if (url === "https://s3.example/upload") return new Response(null, { status: 200 });
    if (url === "/api/images/8/complete") return json({ id: 8, url: "https://cdn.example/me.jpg", caption: "" });
    return json({ showOnAbout: true, photoUrl: "https://cdn.example/me.jpg", links: [] });
  });
  assert.deepEqual(requests.map(({ url }) => url),
    ["/api/images/upload-intents", "https://s3.example/upload", "/api/images/8/complete", "/api/me/profile/photo"]);
  assert.equal(requests[3].method, "PUT");
  assert.equal(requests[3].credentials, "include");
  assert.deepEqual(JSON.parse(requests[3].body), { imageId: 8 });
  assert.equal(profile.photoUrl, "https://cdn.example/me.jpg");
});

test("a failed photo upload never changes the profile photo", async () => {
  const urls = [];
  await assert.rejects(uploadProfilePhoto(photoFile(), async (url) => {
    urls.push(url);
    return url === "/api/images/upload-intents"
      ? json({ id: 8, uploadUrl: "https://s3.example/upload", contentType: "image/jpeg" })
      : new Response(null, { status: 403 });
  }), /Photo upload failed/);
  assert.ok(!urls.includes("/api/me/profile/photo"));

  await assert.rejects(
    uploadProfilePhoto(photoFile(), async () => json({ message: "Choose a JPEG, PNG, or WebP image." }, 400)),
    /JPEG, PNG, or WebP/);
});
