#!/usr/bin/env bash
set -Eeuo pipefail

: "${POSTGRES_HOST:?POSTGRES_HOST não configurado}"
: "${POSTGRES_DB:?POSTGRES_DB não configurado}"
: "${POSTGRES_USER:?POSTGRES_USER não configurado}"
: "${POSTGRES_PASSWORD:?POSTGRES_PASSWORD não configurado}"
: "${BACKUP_ENCRYPTION_PASSPHRASE:?BACKUP_ENCRYPTION_PASSPHRASE não configurado}"
: "${BACKUP_FILE:?Informe somente o nome do arquivo em BACKUP_FILE}"

[[ "${RESTORE_CONFIRMATION:-}" == "RESTAURAR_DADOS_PMPS" ]] || { echo "Restauração recusada: confirmação explícita ausente." >&2; exit 2; }
[[ "$BACKUP_FILE" == "$(basename "$BACKUP_FILE")" && "$BACKUP_FILE" == pmps-backup-*.tar.gz.enc ]] || { echo "Nome de backup inválido." >&2; exit 2; }
BACKUP_PATH="/backups/$BACKUP_FILE"
UPLOAD_DIR=/data/uploads
[[ -f "$BACKUP_PATH" && -f "$BACKUP_PATH.sha256" && "$UPLOAD_DIR" == "/data/uploads" ]] || { echo "Backup ou hash não localizado." >&2; exit 2; }

cd /backups
sha256sum -c "$BACKUP_FILE.sha256"
temporary="$(mktemp -d /tmp/pmps-restore.XXXXXX)"
[[ "$temporary" == /tmp/pmps-restore.* ]] || exit 1
trap '[[ "${temporary:-}" == /tmp/pmps-restore.* ]] && rm -rf -- "$temporary"' EXIT
openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -in "$BACKUP_PATH" -out "$temporary/bundle.tar.gz" -pass env:BACKUP_ENCRYPTION_PASSPHRASE
tar -xzf "$temporary/bundle.tar.gz" -C "$temporary"
(cd "$temporary" && sha256sum -c manifest.sha256)

export PGPASSWORD="$POSTGRES_PASSWORD"
pg_restore --host "$POSTGRES_HOST" --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --clean --if-exists --no-owner --no-privileges "$temporary/database.dump"
mkdir -p "$UPLOAD_DIR"
find "$UPLOAD_DIR" -mindepth 1 -maxdepth 1 -exec rm -rf -- {} +
tar -xzf "$temporary/uploads.tar.gz" -C "$UPLOAD_DIR"
echo "Restauração concluída e integridade verificada. Reinicie a API antes de liberar o acesso."
