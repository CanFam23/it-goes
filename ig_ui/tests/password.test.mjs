import assert from "node:assert/strict";
import { test } from "node:test";
import { changePassword, meetsPasswordRequirements } from "../src/lib/password.mjs";

const json = (body, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { "content-type": "application/json" },
});

test("password rules match the API's", () => {
  assert.equal(meetsPasswordRequirements("New-pass2!"), true);
  for (const weak of ["Sh0rt!", "no-upper1!", "NO-LOWER1!", "No-digits!", "NoSpecial1"]) {
    assert.equal(meetsPasswordRequirements(weak), false, weak);
  }
});

test("changing a password sends all three fields in one PUT", async () => {
  let request;
  const result = await changePassword(
    { currentPassword: "Old-pass1!", newPassword: "New-pass2!", confirmPassword: "New-pass2!" },
    async (url, options) => {
      request = { url, ...options };
      return json({ message: "Password changed. You've been signed out everywhere else." });
    });
  assert.equal(request.url, "/api/me/password");
  assert.equal(request.method, "PUT");
  assert.equal(request.credentials, "include");
  assert.deepEqual(JSON.parse(request.body),
    { currentPassword: "Old-pass1!", newPassword: "New-pass2!", confirmPassword: "New-pass2!" });
  assert.match(result.message, /Password changed/);
});

test("a wrong current password reports the API's message", async () => {
  await assert.rejects(
    changePassword({ currentPassword: "x", newPassword: "New-pass2!", confirmPassword: "New-pass2!" },
      async () => json({ message: "Your current password is incorrect." }, 400)),
    /current password is incorrect/);
});
