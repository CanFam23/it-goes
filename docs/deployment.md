# Deployment

Production runs on one EC2 server with Docker Compose (roadmap step 14, stage 3). All files are in `deploy/`.

| Container | What it runs | Notes |
| --- | --- | --- |
| `caddy` | Caddy 2.8 | The only container with open ports (80/443). Automatic HTTPS for `DOMAIN`. Sets the real client IP. |
| `ui` | Next.js standalone server (`ig_ui/Dockerfile`) | Proxies `/api` to `api:8080`. Settings are baked in at build time. |
| `api` | Spring Boot jar (`ig_api/Dockerfile`) | Not reachable from outside. JSON logs. S3 access through the EC2 instance role. |
| `db` | Postgres 16 + PostGIS 3 (`deploy/db/Dockerfile`) | Data in the `pgdata` volume. The first start creates the `it_goes_app` role and database. |

Memory limits (768 MB API, 384 MB UI, 384 MB DB, 128 MB Caddy) fit a 2 GB `t4g.small`. Each container's logs are capped at 50 MB.

## Run the stack locally

Needs Docker (Docker Desktop, or `brew install colima docker docker-compose && colima start`).

```bash
cd deploy
cp .env.example .env    # fill in the three secrets; keep DOMAIN=localhost
# Optional: SPRING_PROFILES_ACTIVE=dev in .env for demo data
docker compose up --build -d
docker compose logs -f api
```

- **Open the site:** https://localhost. Caddy uses its own local certificate, so the browser warns once. Run `docker compose exec caddy caddy trust` to trust it, or click through.
- **Photo uploads** fail locally: the API container has no AWS credentials, so browsing, sign-in, and posting without photos still work.
- **Stop:** `docker compose down`. Add `-v` to delete the database volume too.

## Settings

`deploy/.env` (git-ignored; template in `deploy/.env.example`) supplies:

- **Hostname:** `DOMAIN`.
- **Secrets:** `POSTGRES_PASSWORD`, `DB_PASSWORD`, and `JWT_SECRET`.
- **UI build settings:** `NEXT_PUBLIC_MAPBOX_TOKEN` and the `IMAGES_*` values. Changing one means rebuilding the `ui` image.
- **Fixed by the compose file:** `CORS_ALLOWED_ORIGINS` is always `https://$DOMAIN`, and `AUTH_COOKIE_SECURE` is always `true`.

On the server, the deploy job writes this file from SSM Parameter Store.

## Still to do (stage 3)

- **CI deploy:** build ARM images in CI, push them to ECR, and deploy them over SSM.
- **AWS setup guide:**
  - **Instance:** the EC2 instance, with IMDSv2 hop limit 2 so containers can use the instance role.
  - **Instance role:** S3 access scoped to the bucket, plus ECR pull.
  - **GitHub access:** the OIDC deploy role.
  - **Secrets:** the parameters in SSM Parameter Store.
  - **Backups:** EBS snapshots.
- **Data:** move existing data with `pg_dump -Fc` / `pg_restore`. Use the custom format, which includes the large objects that trip descriptions are stored in.
- **Domain:** point DNS at the instance's Elastic IP. Add `https://$DOMAIN` to the S3 bucket's CORS rules.
