# Restaurant Cost Intelligence

Einkaufscontrolling für ein Restaurant: KI-gestützte Rechnungserfassung, Preishistorie, Rezept- und Gerichtskalkulation.

- Spezifikation: [docs/spec/prd.md](docs/spec/prd.md) · Begriffe: [GLOSSARY.md](GLOSSARY.md) · Entscheidungen: [docs/adr/](docs/adr/) · Ausgangskonzept: [docs/konzept.md](docs/konzept.md)
- Testkorpus mit Soll-Ergebnissen: [testdata/](testdata/README.md)

## Betrieb

Voraussetzung: Docker mit Compose.

```bash
cp .env.example .env      # ANTHROPIC_API_KEY eintragen
docker compose up -d --build
```

Danach läuft die Anwendung unter <http://localhost:8080> (nur lokal erreichbar). Daten liegen in den Docker-Volumes `db` und `files`.

## Entwicklung

| Teil | Voraussetzung | Befehle |
|---|---|---|
| Backend (`backend/`) | Java 25, Maven, Docker (Testcontainers) | `mvn verify` · lokal starten: `docker compose up -d postgres` und `mvn spring-boot:run` |
| Frontend (`frontend/`) | Node 24 | `npm ci` · `npm start` (Proxy auf :8080) · `npm test` |

- **API-Client:** `mvn test` schreibt `frontend/openapi.json` (Test `OpenApiExportTests`), `npm run gen:api` erzeugt daraus `frontend/src/app/api/`. Beide Dateien werden eingecheckt.
- **Modulgrenzen:** `ModularityTests` prüft die Module nach ADR 0005; Diagramme landen in `backend/target/spring-modulith-docs/`.
- **Ein JAR mit Oberfläche:** `npm run build` im Frontend, dann `mvn -Pfrontend package` im Backend.
- `frontend/.npmrc` setzt `bin-links=false`, die npm-Scripts rufen die Werkzeuge deshalb direkt über `node` auf.
