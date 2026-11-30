# Postgres 16 + PostGIS 3. The postgis/postgis images are amd64-only, and the server is ARM,
# so this adds Debian's PostGIS package to the official multi-arch postgres image.
FROM postgres:16-bookworm
RUN apt-get update \
    && apt-get install -y --no-install-recommends postgresql-16-postgis-3 \
    && rm -rf /var/lib/apt/lists/*
COPY init-app-db.sh /docker-entrypoint-initdb.d/
