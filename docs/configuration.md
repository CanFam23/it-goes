# Configuration

Every setting the two apps read, how to set it locally, and what to check before a production deploy.

## Backend (`ig_api`)

Shared config is in `ig_api/src/main/resources/application.yml`. Values come from environment variables. Locally, Spring also loads `ig_api/.env` (git-ignored; copy `ig_api/.env.example`). A real environment variable overrides `.env`.

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `JWT_SECRET` | yes | none | Base64 HMAC key for signing auth tokens, at least 256 bits (`openssl rand -base64 32`). Startup fails if unset. |
| `DB_USERNAME` | yes | none | Postgres role the API connects as. Use a non-superuser role that owns the app's database. |
| `DB_PASSWORD` | yes | none | That role's password (`openssl rand -hex 32`). |
| `DB_URL` | no | `jdbc:postgresql://localhost:5432/it_goes` | JDBC URL. |
| `AUTH_COOKIE_SECURE` | no | `true` | Marks the auth cookie `Secure`. Set `false` only for local plain-HTTP dev. |
| `CORS_ALLOWED_ORIGINS` | no | `http://localhost:3000` | Comma-separated frontend origins allowed to make credentialed requests and writes. **Read from the real environment only**; putting it in `.env` has no effect. |
| `IMAGES_BUCKET` | no | `it-goes` | S3 bucket for uploads. |
| `IMAGES_REGION` | no | `us-east-2` | That bucket's region. The S3 clients use this instead of the AWS profile's region. |
| `IMAGES_BASE_URL` | no | `https://d1dzvxab0ym7or.cloudfront.net` | Public CloudFront host that serves the bucket's images. |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | no | unset (text) | Set `ecs` for one JSON object per log line in production. JSON lines include `requestId` and `userId` as fields. |

AWS credentials are not app settings. They resolve through the SDK's default chain (env vars, `~/.aws`, or an instance/task role).

Optional local overrides can go in the git-ignored `application.properties` next to `application.yml`; it takes precedence over the YAML.

### Logging

- **Request IDs:** every API request gets a request ID, sent back as the `X-Request-Id` response header. An incoming `X-Request-Id` of 8 to 64 letters, digits, or dashes is kept; any other value is replaced. Text logs show it in brackets on each line, and JSON logs carry it as `requestId`.
- **Access log:** one INFO line per request with method, path (no query string), status, time in ms, and user ID (or `anonymous`). Health checks are not logged.
- **Writes:** trips, ski days, locations, and image uploads are logged at INFO with user and object IDs.
- **No personal data:** logs never contain usernames, emails, or names; users appear only as IDs.
- **Errors:** unexpected errors are logged at ERROR with the method, path, and stack trace. Attempts to change another user's data log a WARN.
- **Expected client errors:** bad input, 404s, expired tokens, and anonymous 401s log at DEBUG or INFO only.
- **Frontend:** server-side page fetches that fail log to the Next.js server output, with the API's request ID. Nothing is logged to visitors' browsers.
- **Debugging locally:** set `LOGGING_LEVEL_COM_IT_GOES_API=DEBUG` to see the DEBUG lines.

## Frontend (`ig_ui`)

Locally, put these in `ig_ui/.env.local` (git-ignored; copy `ig_ui/.env.example`). `next.config.js` reads them at **build** time, so changing them requires a rebuild.

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `NEXT_PUBLIC_MAPBOX_TOKEN` | for `/map` | none | Mapbox GL public token. |
| `BACKEND_URL` | no | `http://localhost:8080` | Target of the `/api/:path*` rewrite. |
| `SITE_URL` | no | `http://localhost:3000` | Public origin for link previews, canonical URLs, `robots.txt`, and the sitemap. Read at runtime; production sets `https://$DOMAIN`. |
| `IMAGES_BASE_URL` | no | same as backend | CloudFront host for the CSP `img-src` and the `next/image` allowed host. |
| `IMAGES_BUCKET` | no | `it-goes` | With `IMAGES_REGION`, forms the S3 origin allowed in CSP `connect-src` for browser uploads. |
| `IMAGES_REGION` | no | `us-east-2` | See above. |

**Keep `IMAGES_*` identical in both apps.** If they differ, images or uploads are blocked by the CSP.

## Local Postgres

The API should connect as a non-superuser role (locally `it_goes_app`) that owns the `it_goes` database, its tables and sequences, and its large objects (trip descriptions are stored as large objects). PostGIS's own objects stay with the superuser. Local `pg_hba.conf` uses `scram-sha-256` for TCP connections, so the password is required.

## Before a production deploy

Settings:

- [ ] `JWT_SECRET`, `DB_USERNAME`, `DB_PASSWORD`, and `DB_URL` come from the host's secret store, not a file in the image or repo.
- [ ] The production database has its own non-superuser app role with a fresh password, distinct from local.
- [ ] `AUTH_COOKIE_SECURE` is unset or `true`, and the site is served over HTTPS.
- [ ] `CORS_ALLOWED_ORIGINS` is the production frontend origin, set as a real environment variable.
- [ ] `IMAGES_*` match between the API and the frontend build.
- [ ] The production frontend origin is added to the S3 bucket's CORS rules (browser `PUT`).
- [ ] The API's AWS credentials are scoped to the bucket and the object operations it uses.
- [ ] `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` is set, so the log service gets JSON lines.

Smoke checks on the deployed instance:

- [ ] The API starts and Flyway reports the schema validated.
- [ ] `GET /api/health/ready` returns `200` (use it for the host's readiness/health probe; `/api/health` is liveness only and never checks the database).
- [ ] Anonymous visitors can load home, trips, a trip page, map, and gallery.
- [ ] Sign-in sets the auth cookie with `Secure` and `HttpOnly`, and the session survives a reload.
- [ ] A signed-in author can upload a photo (browser `PUT` to S3 succeeds) and it then displays through CloudFront.
- [ ] The direct S3 URL for that image returns `403`.
- [ ] The browser console shows no CSP violations on those pages.
- [ ] Data is still there after restarting the API.
