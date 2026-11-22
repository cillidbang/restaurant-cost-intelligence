#!/bin/sh
# Nächtliches Backup (NFR-OPS-2): pg_dump der Datenbank und Archiv der Originaldateien nach $BACKUP_DIR.
# Aufbewahrung: 14 tägliche und 12 monatliche Stände (jeweils der Stand vom 1. des Monats).
# BACKUP_RUN_ONCE=1 erstellt sofort ein Backup und beendet sich (z. B. vor Updates).
set -eu
BACKUP_DIR="${BACKUP_DIR:-/backup}"
BACKUP_AT="${BACKUP_AT:-02:30}"
FILES_DIR="${FILES_DIR:-/data/files}"

backup() {
  day=$(date +%Y-%m-%d)
  mkdir -p "$BACKUP_DIR/daily" "$BACKUP_DIR/monthly"
  pg_dump --format=custom --file="$BACKUP_DIR/daily/rci-$day.dump.part"
  mv "$BACKUP_DIR/daily/rci-$day.dump.part" "$BACKUP_DIR/daily/rci-$day.dump"
  tar -czf "$BACKUP_DIR/daily/files-$day.tar.gz.part" -C "$FILES_DIR" .
  mv "$BACKUP_DIR/daily/files-$day.tar.gz.part" "$BACKUP_DIR/daily/files-$day.tar.gz"
  if [ "$(date +%d)" = "01" ]; then
    cp "$BACKUP_DIR/daily/rci-$day.dump" "$BACKUP_DIR/daily/files-$day.tar.gz" "$BACKUP_DIR/monthly/"
  fi
  prune "$BACKUP_DIR/daily" 14
  prune "$BACKUP_DIR/monthly" 12
  echo "$(date -Iseconds) Backup $day fertig"
}

# Behält je Art (rci-*.dump, files-*.tar.gz) die neuesten N Dateien.
prune() {
  for pattern in 'rci-*.dump' 'files-*.tar.gz'; do
    # shellcheck disable=SC2086
    ls -1 "$1"/$pattern 2>/dev/null | sort -r | tail -n +"$(($2 + 1))" | while read -r old; do rm -f "$old"; done
  done
}

if [ "${BACKUP_RUN_ONCE:-0}" = "1" ]; then
  backup
  exit 0
fi

echo "Backup täglich um $BACKUP_AT nach $BACKUP_DIR"
last=""
while true; do
  now=$(date +%H:%M)
  today=$(date +%Y-%m-%d)
  if [ "$now" = "$BACKUP_AT" ] && [ "$last" != "$today" ]; then
    backup || echo "$(date -Iseconds) Backup FEHLGESCHLAGEN" >&2
    last="$today"
  fi
  sleep 30
done
