#!/bin/bash
# Runs on the server as root, sent by the deploy-production CI job over SSM Run Command.
# The job unpacks the deploy/ files into /opt/it-goes first, then runs this with:
#   DOMAIN, BACKUP_BUCKET, AWS_REGION, API_IMAGE, UI_IMAGE, DB_IMAGE
# It writes .env from SSM Parameter Store, pulls the images, restarts the stack, waits for the API
# to answer through Caddy, and installs the nightly backup timer. See docs/deployment.md.
set -euo pipefail

: "${DOMAIN:?}" "${BACKUP_BUCKET:?}" "${AWS_REGION:?}" "${API_IMAGE:?}" "${UI_IMAGE:?}" "${DB_IMAGE:?}"
cd /opt/it-goes

# The compose file's build contexts point at ../ig_api and ../ig_ui. Images come prebuilt from ECR,
# so nothing is built here, but the paths must exist for Compose to load the file.
mkdir -p ../ig_api ../ig_ui

echo "== Settings"
params=(/it-goes/prod/JWT_SECRET /it-goes/prod/POSTGRES_PASSWORD /it-goes/prod/DB_PASSWORD)
secrets=$(aws ssm get-parameters --region "$AWS_REGION" --with-decryption --names "${params[@]}" \
  --query 'Parameters[].[Name,Value]' --output text)
if [ "$(wc -l <<< "$secrets")" -ne "${#params[@]}" ]; then
  echo "Expected ${#params[@]} parameters from Parameter Store, got: $(cut -f1 <<< "$secrets" | tr '\n' ' ')"
  exit 1
fi
umask 077
tmp=$(mktemp .env.XXXXXX)
{
  echo "DOMAIN=$DOMAIN"
  echo "API_IMAGE=$API_IMAGE"
  echo "UI_IMAGE=$UI_IMAGE"
  echo "DB_IMAGE=$DB_IMAGE"
  # Read by the backup service, not by Compose.
  echo "BACKUP_BUCKET=$BACKUP_BUCKET"
  echo "AWS_REGION=$AWS_REGION"
  while IFS=$'\t' read -r name value; do echo "${name##*/}=$value"; done <<< "$secrets"
} > "$tmp"
mv "$tmp" .env
umask 022

echo "== Pull"
registry=${API_IMAGE%%/*}
aws ecr get-login-password --region "$AWS_REGION" | docker login --username AWS --password-stdin "$registry"
docker compose pull --quiet
docker logout "$registry"

echo "== Start"
docker compose up -d --no-build --remove-orphans
# Caddy reads its config only at start, and unpacking the bundle replaces the bind-mounted
# Caddyfile (a new file the running container can't see). Restart Caddy when it changed.
caddy_sha=$(sha256sum Caddyfile | cut -d' ' -f1)
if [ "$(cat .caddyfile.sha 2> /dev/null)" != "$caddy_sha" ]; then
  docker compose restart caddy
  echo "$caddy_sha" > .caddyfile.sha
fi

echo "== Wait for https://$DOMAIN/api/health/ready"
ready=0
for i in $(seq 1 60); do
  if curl -sf --resolve "$DOMAIN:443:127.0.0.1" "https://$DOMAIN/api/health/ready" > /dev/null; then
    echo "ready after ${i}x5s"; ready=1; break
  fi
  sleep 5
done
if [ "$ready" != 1 ]; then
  echo "The API never became ready."
  docker compose ps
  docker compose logs --no-color --tail 80 api caddy
  exit 1
fi

echo "== Backup timer"
install -m 644 backup/it-goes-backup.service backup/it-goes-backup.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now it-goes-backup.timer
systemctl list-timers it-goes-backup.timer --no-pager

# Old images are no longer needed: a rollback pulls them from ECR again.
docker image prune -af > /dev/null
echo "== Deployed"
docker compose ps
