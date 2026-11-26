#!/usr/bin/env bash
# Restaura una copia de connexus-backups en un proyecto Supabase vacío.
#
# Uso:
#   export DB_URL='postgresql://postgres.<ref>:<password>@<host>:5432/postgres'   # Session pooler
#   ./restaurar.sh copia/connexus.tar.gz.gpg
#
# Requisitos: gpg, tar y psql. Pide la contraseña BACKUP_PASSPHRASE.
set -euo pipefail

ARCHIVO="${1:?Uso: ./restaurar.sh <ruta a connexus.tar.gz.gpg>}"
: "${DB_URL:?Define DB_URL con la cadena de conexión del proyecto nuevo}"

DIR="$(mktemp -d)"
trap 'rm -rf "$DIR"' EXIT

echo "→ Descifrando…"
gpg --decrypt "$ARCHIVO" | tar -xz -C "$DIR"
cd "$DIR"

echo "→ Restaurando roles, esquema y datos…"
psql "$DB_URL" --single-transaction -v ON_ERROR_STOP=1 \
  --file roles.sql \
  --file schema.sql \
  --command 'SET session_replication_role = replica' \
  --file data.sql

echo "→ Restaurando claves de Vault…"
psql "$DB_URL" -v ON_ERROR_STOP=1 <<'SQL'
create temp table _secretos (name text, decrypted_secret text);
\copy _secretos from 'vault_secrets.csv' with csv header
select count(vault.create_secret(s.decrypted_secret, s.name, '')) as claves_restauradas
  from _secretos s
 where not exists (select 1 from vault.secrets v where v.name = s.name);
SQL

echo "✔ Restauración completa. Falta desplegar la Edge Function y apuntar la app y el Worker al proyecto nuevo."
