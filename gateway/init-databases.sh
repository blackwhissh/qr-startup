#!/usr/bin/env bash
# Bootstrap databases + confined service roles (QR-14 / S6).
# Runs once on an empty Postgres volume via docker-entrypoint-initdb.d.
# Passwords for qr_content / qr_analytics / qr_desk match POSTGRES_PASSWORD;
# POSTGRES_USER remains the admin superuser for ops (dump/restore, health).
#
# QR-19: coordinated encrypted backups use this admin role to pg_dump / pg_restore
# the content, analytics, and desk databases together (see deploy/backup.sh and
# deploy/restore.sh). Service roles stay confined to their own database.
set -euo pipefail

pw="${POSTGRES_PASSWORD:?POSTGRES_PASSWORD required for role bootstrap}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v pw="$pw" <<'SQL'
CREATE USER qr_content WITH PASSWORD :'pw';
CREATE USER qr_analytics WITH PASSWORD :'pw';
CREATE USER qr_desk WITH PASSWORD :'pw';

CREATE DATABASE content OWNER qr_content;
CREATE DATABASE analytics OWNER qr_analytics;
CREATE DATABASE desk OWNER qr_desk;

REVOKE CONNECT ON DATABASE content FROM PUBLIC;
REVOKE CONNECT ON DATABASE analytics FROM PUBLIC;
REVOKE CONNECT ON DATABASE desk FROM PUBLIC;

GRANT CONNECT ON DATABASE content TO qr_content;
GRANT CONNECT ON DATABASE analytics TO qr_analytics;
GRANT CONNECT ON DATABASE desk TO qr_desk;
SQL
