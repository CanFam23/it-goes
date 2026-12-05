import test from "node:test";
import assert from "node:assert/strict";

import { getAllTripSummaries, metaDescription, siteUrl, tripJsonLd } from "../src/lib/site.mjs";

test("metaDescription keeps short text and collapses whitespace", () => {
  assert.equal(metaDescription("  Good snow\n\nand   clear skies. "), "Good snow and clear skies.");
  assert.equal(metaDescription(null), "");
});

test("metaDescription cuts long text at a word boundary", () => {
  const text = "word ".repeat(60);
  const out = metaDescription(text, 50);
  assert.ok(out.length <= 50, out);
  assert.ok(out.endsWith("word…"), out);
});

test("siteUrl strips a trailing slash and defaults to local dev", () => {
  const saved = process.env.SITE_URL;
  try {
    process.env.SITE_URL = "https://example.com/";
    assert.equal(siteUrl(), "https://example.com");
    delete process.env.SITE_URL;
    assert.equal(siteUrl(), "http://localhost:3000");
  } finally {
    if (saved === undefined) delete process.env.SITE_URL; else process.env.SITE_URL = saved;
  }
});

test("getAllTripSummaries walks every page", async () => {
  const pages = [
    { trips: [{ id: 3 }, { id: 2 }], numPages: 2 },
    { trips: [{ id: 1 }], numPages: 2 },
  ];
  const urls = [];
  const fetcher = async (url) => {
    urls.push(url);
    const page = Number(new URL(url).searchParams.get("page"));
    return new Response(JSON.stringify(pages[page]), { status: 200 });
  };
  const trips = await getAllTripSummaries(fetcher, 2);
  assert.deepEqual(trips.map((t) => t.id), [3, 2, 1]);
  assert.equal(urls.length, 2);
});

test("getAllTripSummaries stops on an empty site", async () => {
  const fetcher = async () => new Response(JSON.stringify({ trips: [], numPages: 0 }), { status: 200 });
  assert.deepEqual(await getAllTripSummaries(fetcher), []);
});

test("tripJsonLd describes the trip and escapes markup", () => {
  const json = tripJsonLd({
    title: "Couloir </script><b>",
    desc: "Steep and fun.",
    dateOfTrip: "2025-06-01",
    datePosted: "2025-06-03",
    authorName: "Nick Clouse",
    locationName: "Beehive Basin",
    stateCountry: "Montana",
  }, "https://example.com/trips/1");
  assert.ok(!json.includes("<"), json);
  const data = JSON.parse(json);
  assert.equal(data["@type"], "BlogPosting");
  assert.equal(data.headline, "Couloir </script><b>");
  assert.equal(data.datePublished, "2025-06-03");
  assert.equal(data.author.name, "Nick Clouse");
  assert.equal(data.contentLocation.name, "Beehive Basin, Montana");
  assert.equal(data.image, undefined);
});
