import assert from "node:assert/strict";
import {test} from "node:test";
import {uploadTripImage} from "../src/lib/tripImages.mjs";

test("photo upload gets an intent, sends bytes to S3, and completes metadata", async () => {
  const requests = [];
  const file = new Blob(["photo"], {type: "image/jpeg"});
  file.name = "snow.jpg";
  const image = await uploadTripImage(file, async (url, options) => {
    requests.push({url, options});
    if (url === "/api/images/upload-intents") return Response.json({id: 8, uploadUrl: "https://s3.example/upload", contentType: "image/jpeg"});
    if (url === "https://s3.example/upload") return new Response(null, {status: 200});
    return Response.json({id: 8, url: "https://cdn.example/snow.jpg", caption: ""});
  });
  assert.equal(image.id, 8);
  assert.deepEqual(requests.map(({url}) => url), ["/api/images/upload-intents", "https://s3.example/upload", "/api/images/8/complete"]);
  assert.equal(requests[1].options.body, file);
  assert.equal(requests[1].options.headers["Content-Type"], "image/jpeg");
});

test("failed S3 upload never sends completion", async () => {
  const urls = [];
  const file = new Blob(["photo"], {type: "image/jpeg"});
  file.name = "snow.jpg";
  await assert.rejects(uploadTripImage(file, async (url) => {
    urls.push(url);
    return url === "/api/images/upload-intents"
      ? Response.json({id: 8, uploadUrl: "https://s3.example/upload", contentType: "image/jpeg"})
      : new Response(null, {status: 403});
  }), /Photo upload failed/);
  assert.deepEqual(urls, ["/api/images/upload-intents", "https://s3.example/upload"]);
});
