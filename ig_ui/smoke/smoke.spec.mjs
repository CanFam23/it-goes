import { test, expect } from "@playwright/test";
import { localDateString } from "../src/lib/localDate.mjs";

const withUploads = Boolean(process.env.SMOKE_WITH_UPLOADS);
// Demo account from the dev seed (ig_api DataSeeder); exists only in the scratch database.
const DEMO_USER = { username: "nclouse", password: "password" };

// A real JPEG drawn fresh in the browser each run, so no personal photo is uploaded.
async function generatedJpeg(page) {
  const base64 = await page.evaluate(() => {
    const canvas = document.createElement("canvas");
    canvas.width = 320;
    canvas.height = 240;
    const ctx = canvas.getContext("2d");
    ctx.fillStyle = "#2b6cb0";
    ctx.fillRect(0, 0, 320, 240);
    ctx.fillStyle = "#ffffff";
    ctx.font = "bold 32px sans-serif";
    ctx.fillText("smoke test", 70, 130);
    return canvas.toDataURL("image/jpeg", 0.9).split(",")[1];
  });
  return { name: "smoke-test.jpg", mimeType: "image/jpeg", buffer: Buffer.from(base64, "base64") };
}

// Fail any page that logs a CSP violation or throws an uncaught error.
function watchForErrors(page) {
  const problems = [];
  page.on("console", (msg) => {
    if (/Content Security Policy|Refused to/i.test(msg.text())) problems.push(`CSP: ${msg.text()}`);
  });
  page.on("pageerror", (err) => problems.push(`page error: ${err.message}`));
  return problems;
}

test.describe.configure({ mode: "serial" });

test("a visitor can browse home, trips, a trip, the map, the gallery, and About", async ({ page }) => {
  const problems = watchForErrors(page);

  await page.goto("/");
  await expect(page.getByRole("heading", { name: "Recent Trips" })).toBeVisible();

  await page.goto("/trips");
  await expect(page.getByRole("heading", { name: "Trips", exact: true })).toBeVisible();
  const firstTrip = page.locator('a[href^="/trips/"]').filter({ hasNotText: /edit/i }).first();
  await firstTrip.click();
  await expect(page).toHaveURL(/\/trips\/\d+$/);
  await expect(page.locator("main h1")).toBeVisible();

  await page.goto("/map");
  await expect(page.locator("main")).toBeVisible();

  await page.goto("/gallery");
  await expect(page.locator("main")).toBeVisible();

  await page.goto("/about");
  await expect(page.getByRole("heading", { name: "Us" })).toBeVisible();
  // The people list comes from the API (seeded demo users), not a hardcoded list.
  await expect(page.getByRole("link", { name: "Nick on Instagram" })).toBeVisible();

  expect(problems).toEqual([]);
});

test("a demo user can sign in and publish a trip", async ({ page }) => {
  const problems = watchForErrors(page);
  const title = `Smoke test trip ${Date.now()}`;

  await page.goto("/login");
  await page.locator("#username").fill(DEMO_USER.username);
  await page.locator("#password").fill(DEMO_USER.password);
  await page.getByRole("button", { name: "Log In" }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole("button", { name: "Log out" })).toBeVisible();

  // The profile's social links load for the signed-in user.
  await page.goto("/profile");
  await expect(page.locator("#INSTAGRAM-url")).toHaveValue("https://www.instagram.com/nick.clouse");

  await page.goto("/post/trip");
  await page.getByLabel("Title").fill(title);
  await page.getByLabel("Trip date").fill(localDateString());
  await page.getByRole("combobox", { name: /^Location/ }).selectOption({ index: 1 });

  if (withUploads) {
    await page.getByLabel("Trip photos").setInputFiles(await generatedJpeg(page));
    await expect(page.getByText("Uploading photo...")).toBeHidden({ timeout: 30_000 });
    await expect(page.getByLabel("Use as cover")).toBeChecked();
  }

  await page.getByLabel("Trip story").click();
  await page.keyboard.type("Smoke test: it goes.");
  await page.getByRole("button", { name: "Publish trip" }).click();

  await expect(page).toHaveURL(/\/trips\/\d+$/, { timeout: 15_000 });
  await expect(page.locator("main h1")).toHaveText(title);
  await expect(page.getByText("Smoke test: it goes.")).toBeVisible();
  const tripPath = new URL(page.url()).pathname;

  if (withUploads) {
    await page.goto("/gallery");
    const galleryLink = page.locator(`a[href="${tripPath}"]`).first();
    await expect(galleryLink).toBeVisible();
    const img = galleryLink.locator("img").first();
    await expect(img).toBeVisible();
    // The browser actually loaded the image (served through CloudFront via next/image).
    await expect.poll(() => img.evaluate((el) => el.complete && el.naturalWidth > 0), { timeout: 15_000 }).toBe(true);
  }

  // A GET to /logout (what a prefetch or a link does) must not end the session.
  expect((await page.request.get("/logout", { maxRedirects: 0 })).status()).toBe(405);
  await page.goto("/post/trip");
  await expect(page).toHaveURL(/\/post\/trip$/);

  // The navbar's Log out button signs out; protected pages then send you to /login.
  await page.getByRole("button", { name: "Log out" }).click();
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByRole("link", { name: "Log in" })).toBeVisible();
  await page.goto("/post/trip");
  await expect(page).toHaveURL(/\/login$/);

  expect(problems).toEqual([]);
});
