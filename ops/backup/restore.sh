#!/bin/sh
# Stellt einen Backup-Stand wieder her: ops/backup/restore.sh 2026-11-22 [daily|monthly]
# Vorher die App stoppen:  docker compose stop app
# Dann:                    docker compose run --rm backup /ops/restore.sh 2026-11-22
# Danach:                  docker compose start app
set -eu
day="${1:?Datum des Backups angeben, z. B. 2026-11-22}"
kind="${2:-daily}"
BACKUP_DIR="${BACKUP_DIR:-/backup}"
FILES_DIR="${FILES_DIR:-/data/files}"
dump="$BACKUP_DIR/$kind/rci-$day.dump"
files="$BACKUP_DIR/$kind/files-$day.tar.gz"
[ -f "$dump" ] || { echo "Nicht gefunden: $dump" >&2; exit 1; }
[ -f "$files" ] || { echo "Nicht gefunden: $files" >&2; exit 1; }

pg_restore --clean --if-exists --no-owner --dbname="$PGDATABASE" "$dump"
find "$FILES_DIR" -mindepth 1 -delete
tar -xzf "$files" -C "$FILES_DIR"
echo "Wiederhergestellt: $day ($kind)"
