#!/bin/bash
# Nightly database backup, run by it-goes-backup.service on the server. Dumps it_goes in custom
# format (-Fc keeps the large objects trip descriptions are stored in) and uploads it to
# s3://$BACKUP_BUCKET/nightly/. The bucket's lifecycle rule expires old dumps.
set -euo pipefail
cd /opt/it-goes

key="nightly/it_goes-$(date -u +%Y-%m-%dT%H%MZ).dump"
dump=$(mktemp /var/tmp/it_goes.XXXXXX.dump)
trap 'rm -f "$dump"' EXIT

# Dump to a local file first, so a failed dump never leaves a partial object in S3.
docker compose exec -T db pg_dump -Fc -U postgres it_goes > "$dump"
aws s3 cp "$dump" "s3://$BACKUP_BUCKET/$key" --region "$AWS_REGION" --only-show-errors
echo "Uploaded $key ($(du -h "$dump" | cut -f1))"
