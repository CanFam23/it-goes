# Local setup

From a fresh checkout to the app running at http://localhost:3000. Every setting is described in [Configuration](configuration.md).

## 1. Prerequisites

- **Java 21** (the Gradle wrapper downloads Gradle itself)
- **Node.js 20 or newer** and npm
- **PostgreSQL with PostGIS 3**. Either:
  - Homebrew: `brew install postgresql@17 postgis`, then `brew services start postgresql@17`. Check `brew info postgis` to confirm it targets the same PostgreSQL version.
  - Docker: `docker run -d --name it-goes-db -p 5432:5432 -e POSTGRES_PASSWORD=<superuser password> postgis/postgis:16-3.4` (the image the tests use).
- **Docker** (optional): needed only for the backend tests that start a database with Testcontainers.
- **AWS credentials** (optional): needed only for photo uploads. The API uses the SDK's default chain (for example a `~/.aws/credentials` profile) and needs only `s3:PutObject`, `s3:GetObject`, and `s3:DeleteObject` on `it-goes/images/uploads/*`. See [image upload AWS settings](image-upload-aws.md).
- **Mapbox token** (optional): needed only for the map.

## 2. Create the database (one time)

The API connects as its own role, which is not a superuser. Installing PostGIS needs a superuser, so do it here once. Flyway's `CREATE EXTENSION IF NOT EXISTS postgis` then does nothing.

Generate a password with `openssl rand -hex 32`, then connect as a superuser (`psql -d postgres` for Homebrew, or `psql -h localhost -U postgres` for Docker):

```sql
CREATE ROLE it_goes_app LOGIN PASSWORD '<generated password>';
CREATE DATABASE it_goes OWNER it_goes_app;
\c it_goes
CREATE EXTENSION postgis;
```

The database owner also owns its `public` schema on PostgreSQL 15 and newer, so Flyway can create the tables as `it_goes_app`.

Optional hardening: in `pg_hba.conf`, set the `host` lines to `scram-sha-256` instead of `trust` so TCP connections need a password, then reload (`psql -d postgres -c "select pg_reload_conf()"`).

## 3. Configure and start the API

```bash
cd ig_api
cp .env.example .env
```

Fill in `ig_api/.env`:

- `JWT_SECRET`: output of `openssl rand -base64 32`
- `DB_PASSWORD`: the password from step 2 (`DB_USERNAME` is already `it_goes_app`)
- Leave `AUTH_COOKIE_SECURE=false` for local plain-HTTP development.

Start with the `dev` profile the first time to load demo data:

```bash
./gradlew bootRun --args='--spring.profiles.active=dev'
```

Flyway creates the schema on first start. The `dev` seeder adds demo users, trips, and seasons only when every table is empty, so restarting is safe. It runs just after startup, so the demo trips appear a few seconds after the API reports it started. The demo users' placeholder credentials are in `ig_api/src/main/java/com/it_goes/api/config/DataSeeder.java`. Sign-up needs an access code from a signed-in user, so sign in as a demo user first to create one from the profile page. Later starts can omit the profile: `./gradlew bootRun`.

Only users with `show_on_about` set appear on the About page, ordered by `about_order`. There is no UI for this; the seeder flags the demo users, and anyone else is flagged by hand: `UPDATE it_goes_user SET show_on_about = true, about_order = 4 WHERE username = '...';`. Each user edits their own links on the profile page.

Check it:

```bash
curl http://localhost:8080/api/health/ready   # {"status":"UP",...}
```

## 4. Configure and start the UI

```bash
cd ig_ui
npm install
cp .env.example .env.local
```

Set `NEXT_PUBLIC_MAPBOX_TOKEN` in `ig_ui/.env.local` if you want the map. Then:

```bash
npm run dev
```

Open http://localhost:3000. Next.js forwards `/api/*` to the API at `BACKEND_URL` (default `http://localhost:8080`).

## 5. Run the tests

```bash
cd ig_api && ./gradlew test   # backend
cd ig_ui && npm run test      # frontend
cd ig_ui && npm run lint
```

Some backend tests skip unless their dependencies are available:

- The Testcontainers tests (`ApiApplicationTests`, `SkiDayCountingTests`) need Docker running.
- The Postgres transaction tests (`TripCreationTransactionTests`, `TripEditPersistenceTests`) run only when `IT_GOES_TX_TEST_DB_URL` and `IT_GOES_TX_TEST_DB_USER` (and `IT_GOES_TX_TEST_DB_PASSWORD` if the role has one) point at a **disposable** PostGIS database, because they write to it.

## 6. Smoke test

`npm run smoke` (in `ig_ui/`) runs the app end to end in a real browser (Playwright, Chromium) against a throwaway stack:

1. creates a scratch database and role (as your local Postgres superuser, via `psql -d postgres`), with the `dev` demo data;
2. runs the API jar on port 8081 and a production build of the UI on port 3101 (built into `.next-smoke`, so a running `next dev` is unaffected);
3. checks that a visitor can browse home, trips, a trip page, the map, the gallery, and About without CSP violations or page errors, and that a demo user can sign in and publish a trip;
4. stops only the processes it started and drops the scratch database.

It never touches your `it_goes` database or servers on 8080/3000. First time only: `npx playwright install chromium`. Ports can be changed with `SMOKE_API_PORT` and `SMOKE_UI_PORT`.

`npm run smoke -- --with-uploads` also uploads a photo to the real S3 bucket, checks it shows in the gallery through CloudFront, and deletes the uploaded object afterwards. It needs AWS credentials for the upload-scoped user, and the bucket's CORS rule must allow `PUT` from `http://localhost:3101` (an administrator adds that origin once).

## Troubleshooting

- **`password authentication failed` or `no password supplied`:** `DB_USERNAME`/`DB_PASSWORD` in `ig_api/.env` don't match the role, or `.env` is missing. Run the API from `ig_api/` so it finds `.env`.
- **`permission denied to create extension "postgis"`:** run step 2's `CREATE EXTENSION postgis` as a superuser.
- **`permission denied for table ...` or for a large object:** the tables or large objects belong to another role, for example after restoring a dump made by a different user. Change their owner to `it_goes_app`.
- **Writes from the browser are rejected:** set `CORS_ALLOWED_ORIGINS` as a real environment variable if the UI isn't on `http://localhost:3000`. The API doesn't read it from `.env`.
