import assert from "node:assert/strict";
import { test } from "node:test";
import { getGallery } from "../src/lib/getGallery.mjs";

test("getGallery builds URL with default params", async () => {
    let capturedUrl;
    await getGallery({}, async (url) => {
        capturedUrl = url;
        return Response.json({ images: [], numPages: 0 });
    });
    assert.ok(capturedUrl.includes("images?"), `expected images? in URL, got: ${capturedUrl}`);
    assert.ok(capturedUrl.includes("page=0"), `expected page=0 in URL, got: ${capturedUrl}`);
    assert.ok(capturedUrl.includes("size=24"), `expected size=24 in URL, got: ${capturedUrl}`);
    assert.ok(!capturedUrl.includes("locationId"), `expected no locationId in URL, got: ${capturedUrl}`);
});

test("getGallery includes locationId when provided", async () => {
    let capturedUrl;
    await getGallery({ page: 1, locationId: 3 }, async (url) => {
        capturedUrl = url;
        return Response.json({ images: [], numPages: 2 });
    });
    assert.ok(capturedUrl.includes("page=1"), `expected page=1 in URL, got: ${capturedUrl}`);
    assert.ok(capturedUrl.includes("locationId=3"), `expected locationId=3 in URL, got: ${capturedUrl}`);
});
