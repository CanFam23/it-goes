#!/usr/bin/env node
// End-to-end smoke test against a throwaway stack. Never touches the real it_goes
// database or servers already running on 8080/3000.
//
//   npm run smoke                  browse, sign in, create a trip
//   npm run smoke -- --with-uploads  also upload a photo to real S3 and find it in the gallery
//
// Steps: create a scratch Postgres database + role, run the API jar on API_PORT with the
// dev seed, build and start the UI on UI_PORT (separate .next-smoke folder), run
// Playwright, then stop only the processes this script started and drop the database.
// See docs/local-setup.md ("Smoke test").
import { spawn, spawnSync } from "node:child_process";
import { randomBytes } from "node:crypto";
import { createWriteStream, mkdtempSync, readdirSync } from "node:fs";
import { createConnection } from "node:net";
import { tmpdir } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const withUploads = process.argv.includes("--with-uploads");
const API_PORT = Number(process.env.SMOKE_API_PORT || 8081);
const UI_PORT = Number(process.env.SMOKE_UI_PORT || 3101);
const uiDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const apiDir = path.resolve(uiDir, "../ig_api");
const workDir = mkdtempSync(path.join(tmpdir(), "it-goes-smoke-"));
const suffix = randomBytes(4).toString("hex");
const dbName = `it_goes_smoke_${suffix}`;
const dbPassword = randomBytes(32).toString("hex");
const started = [];
let dbCreated = false;

const log = (msg) => console.log(`[smoke] ${msg}`);

function run(cmd, args, opts = {}) {
  const res = spawnSync(cmd, args, { encoding: "utf8", ...opts });
  if (res.status !== 0) {
    throw new Error(`${cmd} ${args.join(" ")} failed:\n${res.stderr || res.stdout}`);
  }
  return res.stdout;
}

// Superuser SQL over the local socket (`psql -d postgres` as the current OS user).
function psql(sql, db = "postgres") {
  return run("psql", ["-d", db, "-v", "ON_ERROR_STOP=1", "-qAt", "-c", sql]);
}

function portInUse(port) {
  return new Promise((resolve) => {
    const socket = createConnection({ port, host: "127.0.0.1" });
    socket.once("connect", () => { socket.destroy(); resolve(true); });
    socket.once("error", () => resolve(false));
  });
}

// Detached so each server gets its own process group we can stop without touching anything else.
function startServer(name, cmd, args, opts) {
  const logPath = path.join(workDir, `${name}.log`);
  const out = createWriteStream(logPath);
  const child = spawn(cmd, args, { ...opts, detached: true, stdio: ["ignore", "pipe", "pipe"] });
  child.stdout.pipe(out);
  child.stderr.pipe(out);
  started.push({ name, child, logPath });
  log(`${name} started (pid ${child.pid}), log: ${logPath}`);
  return child;
}

async function waitFor(label, check, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    for (const { name, child, logPath } of started) {
      if (child.exitCode !== null) throw new Error(`${name} exited early (code ${child.exitCode}); see ${logPath}`);
    }
    try { if (await check()) return; } catch { /* not up yet */ }
    await new Promise((r) => setTimeout(r, 1000));
  }
  throw new Error(`Timed out waiting for ${label}`);
}

async function stopAll() {
  for (const { name, child } of started.reverse()) {
    if (child.exitCode !== null) continue;
    try { process.kill(-child.pid, "SIGTERM"); } catch { /* already gone */ }
    const exited = await Promise.race([
      new Promise((r) => child.once("exit", () => r(true))),
      new Promise((r) => setTimeout(() => r(false), 15000)),
    ]);
    if (!exited) { try { process.kill(-child.pid, "SIGKILL"); } catch { /* gone */ } }
    log(`${name} stopped`);
  }
}

function deleteUploadedObjects() {
  const keys = psql("SELECT s3key FROM image WHERE s3key LIKE 'images/uploads/%'", dbName)
    .split("\n").filter(Boolean);
  const bucket = process.env.IMAGES_BUCKET || "it-goes";
  for (const key of keys) {
    const res = spawnSync("aws", ["s3api", "delete-object", "--bucket", bucket, "--key", key], { encoding: "utf8" });
    log(res.status === 0 ? `deleted s3://${bucket}/${key}` : `could not delete s3://${bucket}/${key}: ${res.stderr.trim()}`);
  }
}

async function main() {
  for (const port of [API_PORT, UI_PORT]) {
    if (await portInUse(port)) throw new Error(`Port ${port} is in use; set SMOKE_API_PORT / SMOKE_UI_PORT`);
  }
  if (withUploads) run("aws", ["sts", "get-caller-identity"]);

  log(`creating scratch database ${dbName}`);
  psql(`CREATE ROLE ${dbName} LOGIN PASSWORD '${dbPassword}'`);
  psql(`CREATE DATABASE ${dbName} OWNER ${dbName}`);
  dbCreated = true;
  psql("CREATE EXTENSION postgis", dbName);

  log("building API jar");
  run("./gradlew", ["-q", "bootJar"], { cwd: apiDir });
  const libs = path.join(apiDir, "build/libs");
  const jar = readdirSync(libs).find((f) => f.endsWith(".jar") && !f.endsWith("-plain.jar"));
  if (!jar) throw new Error("No boot jar found in ig_api/build/libs");

  const uiOrigin = `http://localhost:${UI_PORT}`;
  const apiUrl = `http://localhost:${API_PORT}`;
  // Runs from workDir, so the developer's ig_api/.env is not loaded; everything comes from here.
  startServer("api", "java", ["-jar", path.join(libs, jar)], {
    cwd: workDir,
    env: {
      ...process.env,
      SERVER_PORT: String(API_PORT),
      SPRING_PROFILES_ACTIVE: "dev",
      DB_URL: `jdbc:postgresql://localhost:5432/${dbName}`,
      DB_USERNAME: dbName,
      DB_PASSWORD: dbPassword,
      JWT_SECRET: randomBytes(32).toString("base64"),
      AUTH_COOKIE_SECURE: "false",
      CORS_ALLOWED_ORIGINS: uiOrigin,
    },
  });
  await waitFor("API readiness", async () => (await fetch(`${apiUrl}/api/health/ready`)).ok, 120000);
  // The dev seeder runs just after startup; wait until its trips are visible.
  await waitFor("demo data", async () => {
    const res = await fetch(`${apiUrl}/api/trips?size=1`);
    return res.ok && (await res.json()).trips.length > 0;
  }, 60000);
  log("API ready with demo data");

  const uiEnv = { ...process.env, NEXT_DIST_DIR: ".next-smoke", BACKEND_URL: apiUrl };
  log("building UI (production)");
  run("npx", ["next", "build"], { cwd: uiDir, env: uiEnv });
  startServer("ui", "npx", ["next", "start", "-p", String(UI_PORT)], { cwd: uiDir, env: uiEnv });
  await waitFor("UI", async () => (await fetch(uiOrigin)).ok, 60000);
  log(`UI ready at ${uiOrigin}`);

  const pw = spawnSync("npx", ["playwright", "test", "-c", "smoke/playwright.config.mjs"], {
    cwd: uiDir,
    stdio: "inherit",
    env: { ...process.env, SMOKE_BASE_URL: uiOrigin, SMOKE_WITH_UPLOADS: withUploads ? "1" : "" },
  });
  return pw.status ?? 1;
}

let code = 1;
try {
  code = await main();
} catch (err) {
  console.error(`[smoke] ${err.message}`);
} finally {
  await stopAll();
  if (dbCreated) {
    if (withUploads) {
      try { deleteUploadedObjects(); } catch (err) { log(`S3 cleanup failed: ${err.message}`); }
    }
    try {
      psql(`DROP DATABASE IF EXISTS ${dbName} WITH (FORCE)`);
      psql(`DROP ROLE IF EXISTS ${dbName}`);
      log(`dropped ${dbName}`);
    } catch (err) {
      log(`cleanup failed, drop ${dbName} (database and role) by hand: ${err.message}`);
    }
  }
}
log(code === 0 ? "PASSED" : "FAILED");
process.exit(code);
