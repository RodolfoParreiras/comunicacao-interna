FROM postgres:17-alpine

RUN apk add --no-cache bash openssl tzdata

COPY infra/backup/backup.sh /usr/local/bin/pmps-backup
COPY infra/backup/restore.sh /usr/local/bin/pmps-restore

RUN chmod 0555 /usr/local/bin/pmps-backup /usr/local/bin/pmps-restore

ENTRYPOINT ["/usr/local/bin/pmps-backup"]
