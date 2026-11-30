import assert from "node:assert/strict";
import { test } from "node:test";
import { formFromLinks, linksFromForm, saveProfileLinks } from "../src/lib/socialLinks.mjs";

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
