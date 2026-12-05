#!/bin/bash
# Used by the "Compose smoke test" CI job, from deploy/, once `docker compose up -d` has started
# the stack with SPRING_PROFILES_ACTIVE=dev. Waits for the API through Caddy and Next.js, then
# checks pages, demo data, and headers. Exits non-zero on the first failure.
set -euo pipefail

echo "== Wait for the API through Caddy and Next.js"
ready=0
for i in $(seq 1 60); do
  if curl -skf https://localhost/api/health/ready > /dev/null; then echo "ready after ${i}x5s"; ready=1; break; fi
  sleep 5
done
[ "$ready" = 1 ] || { echo "API never became ready"; exit 1; }

echo "== Check pages, demo data, and headers"
# The dev seeder runs just after startup.
for i in $(seq 1 30); do
  id=$(curl -skf 'https://localhost/api/trips?size=1' | jq -r '.trips[0].id // empty') && [ -n "$id" ] && break
  sleep 2
done
[ -n "${id:-}" ] || { echo "no demo trips"; exit 1; }
for path in / /trips "/trips/$id" /map /gallery /about /login; do
  code=$(curl -sk -o /dev/null -w '%{http_code}' "https://localhost$path")
  echo "$path -> $code"; [ "$code" = 200 ]
done
# Capture output before grepping: `cmd | grep -q` can fail under pipefail when grep
# exits early and the writer gets a broken pipe.
check() { if [ "$2" = ok ]; then echo "ok:   $1"; else echo "FAIL: $1"; failed=1; fi; }
failed=0
page_headers=$(curl -skI https://localhost/)
api_headers=$(curl -skI https://localhost/api/trips)
http_code=$(curl -s -o /dev/null -w '%{http_code}' http://localhost/)
api_logs=$(docker compose logs --no-log-prefix api)
grep -qi '^content-security-policy:' <<< "$page_headers" && r=ok || r=no; check "pages send a CSP header" $r
grep -qi '^x-request-id:' <<< "$api_headers" && r=ok || r=no; check "API sends X-Request-Id" $r
[ "$http_code" = 308 ] && r=ok || r=no; check "HTTP redirects to HTTPS (got $http_code)" $r
grep -q '^{.*"requestId"' <<< "$api_logs" && r=ok || r=no; check "API logs are JSON with requestId" $r
if [ "$failed" = 1 ]; then echo "--- sample API log lines:"; tail -n 5 <<< "$api_logs"; exit 1; fi
