#!/usr/bin/env bash
set -Eeuo pipefail

: "${POSTGRES_HOST:?POSTGRES_HOST não configurado}"
: "${POSTGRES_DB:?POSTGRES_DB não configurado}"
: "${POSTGRES_USER:?POSTGRES_USER não configurado}"
: "${POSTGRES_PASSWORD:?POSTGRES_PASSWORD não configurado}"
: "${BACKUP_ENCRYPTION_PASSPHRASE:?BACKUP_ENCRYPTION_PASSPHRASE não configurado}"

BACKUP_DIR=/backups
UPLOAD_DIR=/data/uploads
INTERVAL_HOURS="${BACKUP_INTERVAL_HOURS:-24}"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-30}"

[[ "$INTERVAL_HOURS" =~ ^[1-9][0-9]*$ ]] || { echo "BACKUP_INTERVAL_HOURS inválido" >&2; exit 1; }
[[ "$RETENTION_DAYS" =~ ^[1-9][0-9]*$ ]] || { echo "BACKUP_RETENTION_DAYS inválido" >&2; exit 1; }
[[ "$BACKUP_DIR" == "/backups" && "$UPLOAD_DIR" == "/data/uploads" ]] || exit 1
mkdir -p "$BACKUP_DIR" "$UPLOAD_DIR"

backup_once() {
  local timestamp temporary bundle encrypted
  timestamp="$(date -u +%Y%m%dT%H%M%SZ)"
  temporary="$(mktemp -d /tmp/pmps-backup.XXXXXX)"
  [[ "$temporary" == /tmp/pmps-backup.* ]] || exit 1
  trap '[[ "${temporary:-}" == /tmp/pmps-backup.* ]] && rm -rf -- "$temporary"' RETURN
  export PGPASSWORD="$POSTGRES_PASSWORD"
  pg_dump --host "$POSTGRES_HOST" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --format=custom --file "$temporary/database.dump"
  tar -czf "$temporary/uploads.tar.gz" -C "$UPLOAD_DIR" .
  (cd "$temporary" && sha256sum database.dump uploads.tar.gz > manifest.sha256)
  printf 'created_at=%s\ndatabase=%s\n' "$timestamp" "$POSTGRES_DB" > "$temporary/manifest.txt"
  bundle="$temporary/pmps-backup-${timestamp}.tar.gz"
  tar -czf "$bundle" -C "$temporary" database.dump uploads.tar.gz manifest.sha256 manifest.txt
  encrypted="$BACKUP_DIR/pmps-backup-${timestamp}.tar.gz.enc"
  openssl enc -aes-256-cbc -salt -pbkdf2 -iter 200000 -in "$bundle" -out "$encrypted" -pass env:BACKUP_ENCRYPTION_PASSPHRASE
  sha256sum "$encrypted" > "$encrypted.sha256"
  chmod 0600 "$encrypted" "$encrypted.sha256"
  find "$BACKUP_DIR" -maxdepth 1 -type f \( -name 'pmps-backup-*.tar.gz.enc' -o -name 'pmps-backup-*.tar.gz.enc.sha256' \) -mtime "+$RETENTION_DAYS" -delete
  touch /tmp/last-backup-success
  echo "Backup criptografado concluído: $(basename "$encrypted")"
}

while true; do
  backup_once
  [[ "${BACKUP_RUN_ONCE:-false}" == "true" ]] && exit 0
  sleep "${INTERVAL_HOURS}h"
done
