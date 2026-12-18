#!/usr/bin/env bash
# Idempotent QR-14 role bootstrap for existing Postgres volumes.
# gateway/init-databases.sh only runs on first init; production needs this every deploy.
# Safe to re-run. Does not print password values.
set -euo pipefail

ROOT="${KARTE_ROOT:-/opt/karte}"
COMPOSE=(docker compose)
if [[ -n "${COMPOSE_PROJECT_NAME:-}" ]]; then
  COMPOSE+=(-p "$COMPOSE_PROJECT_NAME")
fi
COMPOSE+=(-f "${ROOT}/docker-compose.yml")

POSTGRES_USER="${POSTGRES_USER:-qr}"
pw="${POSTGRES_PASSWORD:?POSTGRES_PASSWORD required}"

echo "Ensuring confined DB roles (qr_content / qr_analytics / qr_desk)…"

ready=0
for ((i = 1; i <= 60; i++)); do
  if "${COMPOSE[@]}" exec -T postgres \
    psql -U "$POSTGRES_USER" -d postgres -At -c 'select 1' >/dev/null 2>&1; then
    ready=1
    break
  fi
  sleep 1
done
[[ "$ready" == "1" ]] || {
  echo "Postgres never became reachable as ${POSTGRES_USER}" >&2
  exit 1
}

# Create / rotate role passwords. -v pw= uses client-side quoting (handles special chars).
"${COMPOSE[@]}" exec -T postgres \
  psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 -v pw="$pw" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', rol, :'pw')
FROM (VALUES ('qr_content'), ('qr_analytics'), ('qr_desk')) AS t(rol)
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = t.rol)
\gexec

ALTER ROLE qr_content WITH PASSWORD :'pw';
ALTER ROLE qr_analytics WITH PASSWORD :'pw';
ALTER ROLE qr_desk WITH PASSWORD :'pw';
SQL

grant_db() {
  local db="$1" role="$2"
  local exists
  exists="$("${COMPOSE[@]}" exec -T postgres \
    psql -U "$POSTGRES_USER" -d postgres -At \
    -c "SELECT 1 FROM pg_database WHERE datname = '${db}'" | tr -d '[:space:]')"
  if [[ "$exists" != "1" ]]; then
    "${COMPOSE[@]}" exec -T postgres \
      psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 \
      -c "CREATE DATABASE ${db} OWNER ${role}"
  fi

  "${COMPOSE[@]}" exec -T postgres \
    psql -U "$POSTGRES_USER" -d postgres -v ON_ERROR_STOP=1 <<SQL
REVOKE CONNECT ON DATABASE ${db} FROM PUBLIC;
GRANT CONNECT ON DATABASE ${db} TO ${role};
GRANT CONNECT ON DATABASE ${db} TO ${POSTGRES_USER};
SQL

  "${COMPOSE[@]}" exec -T postgres \
    psql -U "$POSTGRES_USER" -d "$db" -v ON_ERROR_STOP=1 <<SQL
GRANT USAGE, CREATE ON SCHEMA public TO ${role};
GRANT ALL PRIVILEGES ON ALL TABLES IN SCHEMA public TO ${role};
GRANT ALL PRIVILEGES ON ALL SEQUENCES IN SCHEMA public TO ${role};
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO ${role};
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON SEQUENCES TO ${role};
DO \$\$
DECLARE r record;
BEGIN
  FOR r IN SELECT tablename FROM pg_tables WHERE schemaname = 'public' LOOP
    EXECUTE format('ALTER TABLE public.%I OWNER TO ${role}', r.tablename);
  END LOOP;
  FOR r IN SELECT sequence_name FROM information_schema.sequences WHERE sequence_schema = 'public' LOOP
    EXECUTE format('ALTER SEQUENCE public.%I OWNER TO ${role}', r.sequence_name);
  END LOOP;
END \$\$;
SQL
}

grant_db content qr_content
grant_db analytics qr_analytics
grant_db desk qr_desk

# Acceptance: service roles must not CONNECT to foreign databases.
for pair in "qr_content:analytics" "qr_content:desk" "qr_analytics:content" "qr_desk:content"; do
  role="${pair%%:*}"
  db="${pair##*:}"
  if "${COMPOSE[@]}" exec -T -e PGPASSWORD="$pw" postgres \
    psql -U "$role" -h localhost -d "$db" -At -c 'select 1' >/dev/null 2>&1; then
    echo "ERROR: ${role} unexpectedly can CONNECT to ${db}" >&2
    exit 1
  fi
done

echo "DB roles ready."
