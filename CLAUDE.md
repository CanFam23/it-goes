# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Critical Rules

- **NEVER PUSH OR COMMIT WITHOUT EXPLICIT USER PERMISSION**
- Always state assumptions and tradeoffs before coding non-trivial changes
- Keep changes surgical: touch only files needed for the request, match existing patterns

## Paths

- **AI Vault**: `~/aiVault` — local AI reference/resource vault

## Project Overview

A full-stack ski trip blog. Users create posts with a Lexical rich-text editor, attach photos, and browse trips via maps and charts. Only authenticated users can post.

- **Frontend**: `ig_ui/` — Next.js 15 / React 19 / Tailwind CSS 4
- **Backend**: `ig_api/` — Spring Boot 3.5.4 / Java 21 / Gradle
- **Database**: PostgreSQL + PostGIS, managed by Flyway migrations
- **Storage**: AWS S3 (direct browser uploads via presigned URLs) + CloudFront CDN

## Commands

### Frontend (`ig_ui/`)
```bash
npm run dev      # Dev server at http://localhost:3000
npm run build    # Production build
npm run lint     # ESLint
npm run test     # Node test runner (runs *.test.mjs files)
```

### Backend (`ig_api/`)
```bash
./gradlew build          # Compile + test
./gradlew test           # Run JUnit 5 tests
./gradlew bootRun        # Dev server at http://localhost:8080
```

To run a single backend test class:
```bash
./gradlew test --tests "com.it_goes.api.controller.TripImagePathTests"
```

## Architecture

### Frontend–Backend Connection

Next.js rewrites `/api/:path*` → `${BACKEND_URL}/api/:path*` (default: `http://localhost:8080`). All frontend API calls use relative `/api/` paths. Auth is a JWT stored in an HTTP-only cookie, sent with `credentials: "include"`.

Environment variables:
- `BACKEND_URL` — backend base URL for the Next.js rewrite (default: `http://localhost:8080`)
- `CORS_ALLOWED_ORIGINS` — allowed origins for Spring Security CORS filter (default: `http://localhost:3000`)
- `NEXT_PUBLIC_MAPBOX_TOKEN` — Mapbox GL token (put in `ig_ui/.env.local`)
- `JWT_SECRET` — **required** by the backend; base64 HMAC key (`openssl rand -base64 32`). Locally it lives in `ig_api/.env` (git-ignored, auto-loaded); a real env var overrides it. Never commit it.
- `DB_USERNAME` / `DB_PASSWORD` — **required** by the backend; Postgres credentials for the non-superuser app role (`it_goes_app` locally, in `ig_api/.env`). `DB_URL` overrides the JDBC URL (default: `jdbc:postgresql://localhost:5432/it_goes`). Local Postgres requires passwords for TCP connections (`scram-sha-256`).
- `IMAGES_BUCKET` / `IMAGES_REGION` / `IMAGES_BASE_URL` — S3 bucket, its region, and the public CloudFront host (defaults in `ig_api/src/main/resources/application.yml`: `it-goes`, `us-east-2`, the current distribution). `IMAGES_BASE_URL` is also read by `ig_ui/next.config.js` (CSP `img-src`, `next/image` host) — keep the two in sync.

### Backend Structure

```
controller/   REST endpoints — delegate to services, never to repos directly
service/      Business logic, @Transactional boundaries
jpa/model/    JPA entities
jpa/repo/     Spring Data repositories
dto/          Request/response objects (keep API contracts separate from entities)
config/security/  Spring Security chain, JWT filter, CORS filter, AWS beans
```

Key services:
- `TripServiceImpl` — trip CRUD, assembles DTOs from multiple repos
- `TripImageService` — S3 presigned URL flow, persists images after upload confirmation
- `TripBody` — serializes/deserializes Lexical editor JSON stored in a PostgreSQL OID column

### Image Upload Flow (3-step)

1. Frontend POSTs `/api/images/upload-intents` → gets presigned S3 PUT URL + intent ID
2. Browser PUTs file directly to S3 using presigned URL
3. Frontend POSTs `/api/images/{id}/complete` → server verifies upload and persists `Image` entity

### Database Migrations

Flyway migration files live in `ig_api/src/main/resources/db/migration/`. Hibernate runs with `ddl-auto: validate`—never use `create` or `create-drop`. Add a new `V{n}__description.sql` file for schema changes.

### Frontend Patterns

- API logic lives in `ig_ui/src/lib/*.mjs` (e.g., `tripCreate.mjs`, `tripImages.mjs`)
- `requestJson.mjs` wraps `fetch` with error handling—use it instead of raw `fetch`
- Rich text uses Lexical (`TripEditor.js`, `TripImageNode.js`); serialized JSON is stored server-side
- Tests use the Node built-in test runner with `*.test.mjs` files alongside `lib/`

### OpenAPI

`docs/openapi.yaml` is the canonical API contract. Keep it in sync when adding or changing endpoints.
