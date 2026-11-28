#!/usr/bin/env bash
# Runs once, as the image's superuser, the first time PostgreSQL starts on an empty volume (design D2, D3).
# Each deployable gets its own login role and its own database, and neither role nor PUBLIC can connect to the other's.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
    -v ingester_password="$INGESTER_DB_PASSWORD" \
    -v answering_password="$ANSWERING_DB_PASSWORD" <<-'SQL'
	CREATE ROLE ingester LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'ingester_password';
	CREATE ROLE answering LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'answering_password';
	CREATE DATABASE ingester OWNER ingester;
	CREATE DATABASE answering OWNER answering;
	REVOKE ALL ON DATABASE ingester FROM PUBLIC;
	REVOKE ALL ON DATABASE answering FROM PUBLIC;
SQL

# pgvector is not a trusted extension, so only a superuser can create it. Answering's first migration
# then finds it in place (design D3).
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname answering <<-'SQL'
	CREATE EXTENSION IF NOT EXISTS vector;
SQL
