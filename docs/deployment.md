# Deployment

Production runs on one EC2 server with Docker Compose. All files are in `deploy/`.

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

On the server, the deploy job writes this file from SSM Parameter Store (see [Deploys](#deploys)).

## Deploys

Every push to `main` deploys once all CI checks pass. The `deploy-production` job in `.github/workflows/ci.yml`:

1. Signs in to AWS as the `it-goes-github-deploy` role through GitHub OIDC (no stored AWS keys).
2. Builds the `api` and `ui` images on an ARM runner and pushes them to ECR, tagged with the commit SHA. The `db` image is tagged with the hash of `deploy/db/` and only rebuilt when that folder changes, so Postgres doesn't restart on every deploy.
3. Sends the `deploy/` files and `deploy/server-deploy.sh` to the server with SSM Run Command, then waits for the result.

`server-deploy.sh` runs on the server as root, in `/opt/it-goes`. It writes `.env` from SSM Parameter Store (`/it-goes/prod/*`), pulls the images, runs `docker compose up -d`, and fails unless `https://$DOMAIN/api/health/ready` answers within 5 minutes. The `api` and `ui` containers are recreated, so the site is down for a few seconds during a deploy.

The job reads these GitHub Actions **variables** (not secrets):

| Variable | Value |
| --- | --- |
| `AWS_REGION` | Region of the ECR repos, instance, and parameters |
| `AWS_DEPLOY_ROLE_ARN` | ARN of the deploy role |
| `EC2_INSTANCE_ID` | The production instance |
| `DOMAIN` | Public hostname, without `https://` |
| `BACKUP_BUCKET` | S3 bucket for the nightly database dumps |
| `NEXT_PUBLIC_MAPBOX_TOKEN` | Baked into the UI image; ships to browsers anyway |

**Roll back:** re-run the `deploy-production` job from an earlier successful run. ECR keeps the last 5 images per repository. Database migrations do not roll back.

**Shell access:** there is no SSH. Use Session Manager (EC2 console → Connect, or `aws ssm start-session --target <instance-id>`), then `cd /opt/it-goes && sudo docker compose logs -f api`.

## Backups

- **Database:** a systemd timer (`it-goes-backup.timer`, installed by each deploy) runs `deploy/backup/backup.sh` at 08:00 UTC. It dumps `it_goes` with `pg_dump -Fc`, which keeps the large objects that trip descriptions are stored in, and uploads it to `s3://$BACKUP_BUCKET/nightly/`. The bucket's lifecycle rule expires old dumps. Run one by hand with `sudo systemctl start it-goes-backup`, then check `sudo journalctl -u it-goes-backup -n 20`.
- **Disk:** Data Lifecycle Manager snapshots volumes tagged `Backup=daily` every day and keeps 7.
- **Restore a dump:** stop `api` and `ui`, recreate the database, and run `pg_restore` as below. To move existing data onto a new server, upload a local `pg_dump -Fc` to the backups bucket first.

```bash
cd /opt/it-goes
sudo docker compose stop api ui
aws s3 cp s3://<backup bucket>/nightly/<file>.dump /tmp/restore.dump
sudo docker compose exec -T db dropdb -U postgres it_goes
sudo docker compose exec -T db createdb -U postgres -O it_goes_app it_goes
sudo docker compose exec -T db psql -U postgres -d it_goes -c "CREATE EXTENSION IF NOT EXISTS postgis"
sudo docker compose exec -T db pg_restore -U postgres -d it_goes --no-owner --role=it_goes_app < /tmp/restore.dump
sudo docker compose up -d
rm /tmp/restore.dump
```
