import assert from "node:assert/strict";
import {test} from "node:test";
import {localDateString} from "../src/lib/localDate.mjs";

test("uses the local calendar date, not the UTC one", () => {
  // Built from local fields, so this is 9 pm local time whatever the machine's zone.
  assert.equal(localDateString(new Date(2026, 10, 29, 21, 0)), "2026-11-29");
});

test("pads single-digit months and days", () => {
  assert.equal(localDateString(new Date(2026, 0, 5)), "2026-01-05");
});
