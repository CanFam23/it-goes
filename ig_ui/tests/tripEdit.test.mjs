import assert from "node:assert/strict";
import {test} from "node:test";
import {updateTrip, deleteTrip, editableBody} from "../src/lib/tripEdit.mjs";

test("trip edit sends the current form and preserves the route by default", async () => {
  let request;
  await updateTrip(7, {title: "Edited", dateOfTrip: "2025-01-10", locationId: "2",
    participantIds: [3], body: {root: {type: "root", children: []}}}, async (url, options) => {
    request = {url, ...options};
    return new Response(JSON.stringify({id: 7}), {status: 200, headers: {"content-type": "application/json"}});
  });
  assert.equal(request.url, "/api/trips/7");
  assert.equal(request.method, "PATCH");
  assert.equal(request.credentials, "include");
  assert.equal(JSON.parse(request.body).route, null);
  assert.equal(JSON.parse(request.body).removeRoute, false);
});

test("trip deletion uses the author endpoint", async () => {
  let request;
  await deleteTrip(7, async (url, options) => {
    request = {url, ...options};
    return new Response(null, {status: 204});
  });
  assert.equal(request.url, "/api/trips/7");
  assert.equal(request.method, "DELETE");
});

test("older plain text trips can be loaded into the editor", () => {
  const description = "First line\nSecond line\n\nThird line";
  const body = editableBody({desc: description});
  assert.equal(body.root.children.map((paragraph) => paragraph.children.map((node) => node.text).join("")).join("\n"), description);
});

test("route removal is explicit", async () => {
  let body;
  await updateTrip(7, {title: "Edited", dateOfTrip: "2025-01-10", locationId: "2",
    body: {root: {type: "root", children: []}}, removeRoute: true}, async (url, options) => {
    body = JSON.parse(options.body);
    return new Response(JSON.stringify({id: 7}), {status: 200, headers: {"content-type": "application/json"}});
  });
  assert.equal(body.removeRoute, true);
  assert.equal(body.route, null);
});
