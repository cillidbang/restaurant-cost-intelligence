# Restaurant Cost Intelligence

Einkaufscontrolling für ein Restaurant: KI-gestützte Rechnungserfassung, Preishistorie, Rezept- und Gerichtskalkulation.

- Spezifikation: [docs/spec/prd.md](docs/spec/prd.md) · Begriffe: [GLOSSARY.md](GLOSSARY.md) · Entscheidungen: [docs/adr/](docs/adr/) · Ausgangskonzept: [docs/konzept.md](docs/konzept.md)
- Testkorpus mit Soll-Ergebnissen: [testdata/](testdata/README.md)

## Betrieb

Voraussetzung: Docker mit Compose.

```bash
cp .env.example .env      # Anbieter wählen und dessen Schlüssel eintragen (siehe unten)
docker compose up -d --build
```

Danach läuft die Anwendung unter <http://localhost:8080> (nur lokal erreichbar). Daten liegen in den Docker-Volumes `db` und `files`.

**Backup:** Der Dienst `backup` sichert jede Nacht (Standard 02:30, `RCI_BACKUP_AT`) Datenbank und Originaldateien nach `RCI_BACKUP_DIR` (Standard `./backup`, z. B. auf einen OneDrive- oder NAS-Ordner setzen) und behält 14 tägliche und 12 monatliche Stände. Sofortiges Backup: `docker compose run --rm -e BACKUP_RUN_ONCE=1 backup`. Wiederherstellen:

```bash
docker compose stop app
docker compose run --rm backup /ops/restore.sh 2026-11-22   # Datum des Stands; monatlich: … 2026-11-01 monthly
docker compose start app
```

Die Anwendung ist nicht das gesetzliche Belegarchiv; Originale bleiben zusätzlich in der Buchhaltung.

## Entwicklung

| Teil | Voraussetzung | Befehle |
|---|---|---|
| Backend (`backend/`) | Java 25, Maven, Docker (Testcontainers) | `mvn verify` · lokal starten: `docker compose up -d postgres` und `mvn spring-boot:run` |
| Frontend (`frontend/`) | Node 24 | `npm ci` · `npm start` (Proxy auf :8080) · `npm test` · E2E gegen eine laufende App mit leerer DB: `RCI_E2E_URL=http://localhost:8080 npm run e2e` |

- **API-Client:** `mvn test` schreibt `frontend/openapi.json` (Test `OpenApiExportTests`), `npm run gen:api` erzeugt daraus `frontend/src/app/api/`. Beide Dateien werden eingecheckt.
- **Modulgrenzen:** `ModularityTests` prüft die Module nach ADR 0005; Diagramme landen in `backend/target/spring-modulith-docs/`.
- **Ein JAR mit Oberfläche:** `npm run build` im Frontend, dann `mvn -Pfrontend package` im Backend.
- `frontend/.npmrc` setzt `bin-links=false`, die npm-Scripts rufen die Werkzeuge deshalb direkt über `node` auf.

## KI-Extraktion und Golden-Tests

Text-PDFs, Scans und Fotos liest ein Sprachmodell über den Port `LlmClient`, wählbar mit `RCI_LLM_PROVIDER`:

| Anbieter | `RCI_LLM_PROVIDER` | Schlüssel | Modell |
|---|---|---|---|
| Anthropic (Standard) | `anthropic` | `ANTHROPIC_API_KEY` | `claude-opus-5-5`, Structured Outputs, Effort high |
| OpenAI | `openai` | `OPENAI_API_KEY` | `gpt-6.2-sol` (`RCI_OPENAI_MODEL`), Responses API mit strikten Structured Outputs, Reasoning-Effort high |

Prompts, Schema, Quellabgleich und Prüfregeln sind für beide gleich. Ohne Schlüssel des gewählten Anbieters werden Belege von Hand erfasst.

- **Jeder Build** spielt aufgezeichnete Antworten aus `testdata/llm-recordings/<anbieter>/` ab und vergleicht das Ergebnis feldweise mit den Soll-Ergebnissen (`GoldenExtractionTests`, Bericht in `backend/target/golden-report-<anbieter>.md`). Keine Metrik darf unter `testdata/baseline-<anbieter>.json` fallen.
- **Vor jedem Prompt-, Schema- oder Modellwechsel** (und einmal zu Beginn) live laufen lassen und Aufzeichnungen erneuern:

  ```bash
  cd backend
  ANTHROPIC_API_KEY=… mvn verify -Pgolden-live -Drci.golden.write-baseline=true
  # oder für OpenAI:
  OPENAI_API_KEY=… mvn verify -Pgolden-live -Drci.llm.provider=openai -Drci.golden.write-baseline=true
  ```

  Danach `testdata/llm-recordings/<anbieter>/` und `testdata/baseline-<anbieter>.json` einchecken. Der Bericht `backend/target/golden-report-<anbieter>.md` erlaubt den direkten Vergleich der beiden Modelle. `-Drci.golden.write-baseline=true` nur setzen, wenn die neue Genauigkeit gewollt ist.
- Ohne echtes Modell prüfen `TextPathWithoutModelTests` und `TextPdfFlowIntegrationTests` Textschicht, Quellabgleich, Injection-Erkennung und Prüfentwurf mit einem Test-Doppel, das wie ein fehlerfreies Modell antwortet.
