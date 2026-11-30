#!/bin/bash
# Runs once, when the data volume is empty. Creates the non-superuser app role that owns the
# it_goes database, and installs PostGIS as the superuser (the app role cannot).
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres -v app_password="$APP_DB_PASSWORD" <<'SQL'
CREATE ROLE it_goes_app LOGIN PASSWORD :'app_password';
CREATE DATABASE it_goes OWNER it_goes_app;
SQL

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname it_goes -c "CREATE EXTENSION postgis;"
