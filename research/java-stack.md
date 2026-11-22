# Research: Java-Stack für Backend, Hintergrundjobs und Frontend

> Wayfinder-Ticket [#2](https://github.com/cillidbang/restaurant-cost-intelligence/issues/2), Karte [#1](https://github.com/cillidbang/restaurant-cost-intelligence/issues/1). Stand: 2026-11-22.
> Rahmen aus der Karte: Java gesetzt, lokaler Betrieb per Docker Compose, ein Restaurant, keine Logins, Cloud-LLM hinter austauschbarer Schnittstelle, ca. 30+ Rechnungen/Monat (Genauigkeit vor Durchsatz/Kosten).

## Kurzfassung (Empfehlung)

| Baustein | Empfehlung | Hauptgrund |
|---|---|---|
| Laufzeit | Java 25 (LTS) | aktuelle LTS; Spring AI 2.1 setzt nur Java 17 voraus |
| Backend | **Spring Boot 4.2** | größtes Ökosystem; Spring AI 2.1 wird direkt gegen Boot 4.2.0 gebaut; Startzeit/Native-Image-Vorteile von Quarkus sind für eine lokale Einzelinstanz irrelevant |
| LLM-Integration | **Spring AI 2.1** hinter eigenem Port `InvoiceExtractor` | `.entity(Record.class)` mit provider-nativer JSON-Schema-Erzwingung *und* Schema-Validierung mit Selbstkorrektur; PDF-Input und Anthropic Citations; Anbieterwechsel per Konfiguration |
| Hintergrundjobs | **JobRunr 9 (OSS)** auf PostgreSQL; Alternative db-scheduler 17 | keine Zusatzinfrastruktur, Retry mit Backoff out of the box, Dashboard; Idempotenz bleibt Aufgabe der Fachlogik |
| Persistenz | **PostgreSQL + Spring Data JPA / Hibernate 7**, **Flyway**, `BigDecimal` ↔ `numeric` | Standardweg in Spring Boot; Rechnung/Positionen/Zuordnungen sind klassisches Aggregat-CRUD; jOOQ nur für spätere Analyse-Queries erwägen |
| Frontend | **Angular 22 + ngx-extended-pdf-viewer (pdf.js)** als SPA, separat oder vom Boot-Jar ausgeliefert | Prüfansicht braucht reichhaltige Client-Interaktion (PDF-Viewer, Hervorhebung, Inline-Edit); Angular-Vorkenntnis; ausgereifter pdf.js-Wrapper für Angular |

## Aktuelle Versionen (Primärquellen, GitHub-Releases, Stand 2026-11-22)

| Projekt | Aktuell | Quelle |
|---|---|---|
| Spring Boot | 4.2.0 (2026-11-19), parallel gepflegt 4.1.3, 4.0.10 | [Releases](https://github.com/spring-projects/spring-boot/releases) |
| Spring AI | 2.1.0 (2026-11-20), 2.0.3 | [Releases](https://github.com/spring-projects/spring-ai/releases) |
| Spring Modulith | 2.2.0 (2026-11-19) | [Releases](https://github.com/spring-projects/spring-modulith/releases) |
| Quarkus | 3.40.1.2 / 3.33.4.2 (2026-11-09) | [Releases](https://github.com/quarkusio/quarkus/releases) |
| Quarkus LangChain4j | 1.15.1 (2026-11-12) | [Releases](https://github.com/quarkiverse/quarkus-langchain4j/releases) |
| Micronaut Core | 5.2.25 (2026-11-17) | [Releases](https://github.com/micronaut-projects/micronaut-core/releases) |
| LangChain4j | 1.24.0 (2026-11-18) | [Releases](https://github.com/langchain4j/langchain4j/releases) |
| Anthropic Java SDK | 3.12.0 (2026-11-20) | [Releases](https://github.com/anthropics/anthropic-sdk-java/releases) |
| OpenAI Java SDK | 4.111.0 (2026-11-20) | [Releases](https://github.com/openai/openai-java/releases) |
| Google GenAI Java SDK | 2.6.0 (2026-11-18) | [Releases](https://github.com/googleapis/java-genai/releases) |
| JobRunr | 9.0.5 (2026-11-17) | [Releases](https://github.com/jobrunr/jobrunr/releases) |
| db-scheduler | 17.1.0 (2026-11-14) | [Releases](https://github.com/kagkarlsson/db-scheduler/releases) |
| Hibernate ORM | 7.4.17 (2026-11-19) | [Releases](https://github.com/hibernate/hibernate-orm/releases) |
| jOOQ | 3.21.10 (2026-11-17) | [Releases](https://github.com/jOOQ/jOOQ/releases) |
| Flyway | 13.13.0 (2026-11-19) | [Releases](https://github.com/flyway/flyway/releases) |
| Liquibase | 5.0.4 (2026-08-20) | [Releases](https://github.com/liquibase/liquibase/releases) |
| Apache PDFBox | 3.0.8 | [Tags](https://github.com/apache/pdfbox/tags) |
| Angular | 22.3.0 (2026-11-18) | [Releases](https://github.com/angular/angular/releases) |
| React | 19.3.1 (2026-10-14) | [Releases](https://github.com/facebook/react/releases) |
| Vaadin Platform | 25.3.5 (2026-11-02) | [Releases](https://github.com/vaadin/platform/releases) |
| htmx | 4.0.2 (2026-11-18) | [Releases](https://github.com/bigskysoftware/htmx/releases) |
| pdf.js | 6.5.438 (2026-11-01) | [Releases](https://github.com/mozilla/pdf.js/releases) |
| ngx-extended-pdf-viewer | 32.0.2 (2026-11-16), Apache-2.0 | [Releases](https://github.com/stephanrauh/ngx-extended-pdf-viewer/releases) |
| react-pdf | 11.1.0 (2026-11-14) | [Releases](https://github.com/wojtekmaj/react-pdf/releases) |

## 1. Backend-Framework: Spring Boot vs. Quarkus vs. Micronaut

**Befunde**

- Spring Boot veröffentlicht alle sechs Monate (Mai/November) eine Minor-Version; Minor-Versionen werden mindestens 12 Monate, Major-Versionen mindestens 3 Jahre unterstützt ([Supported Versions, Wiki](https://github.com/spring-projects/spring-boot/wiki/Supported-Versions)). 4.2.0 ist am 2026-11-19 erschienen.
- Spring AI 2.1.0 ist gegen `spring-boot.version` 4.2.0 gebaut und setzt `java.version` 17 voraus ([pom.xml @ v2.1.0](https://github.com/spring-projects/spring-ai/blob/v2.1.0/pom.xml)). Boot und Spring AI passen damit versionsgenau zusammen.
- Spring Boot 4.2 bringt Docker-Compose-Integration für die Entwicklung (der Release-Fix „PostgreSQL database names in Docker Compose JDBC URLs are not URL encoded“ zeigt, dass sie aktiv gepflegt wird) ([Release v4.2.0](https://github.com/spring-projects/spring-boot/releases/tag/v4.2.0)).
- Quarkus hat mit quarkus-langchain4j eine gleichwertig ausgereifte LLM-Integration; JobRunr 9 unterstützt explizit „Quarkus 3.40 LTS“ und Micronaut 5 ([JobRunr Releases](https://github.com/jobrunr/jobrunr/releases)). Technisch wären alle drei tragfähig.
- Die Stärken von Quarkus/Micronaut (schneller Start, geringer Speicher, Native Image) zahlen sich vor allem bei Serverless/vielen Instanzen aus. Bei einer lokal laufenden Einzelinstanz mit ca. 30 Rechnungen/Monat spielen sie keine Rolle.

**Empfehlung: Spring Boot 4.2.** Größtes Ökosystem (Spring Data, Spring AI, Spring Modulith, db-scheduler-/JobRunr-Starter), meiste Doku und Beispiele, und Spring Modulith hilft später beim Modulschnitt (offener Punkt der Karte).

**Trade-offs:** Größerer Speicherbedarf und langsamerer Start als Quarkus (hier unerheblich). Spring-Boot-4-Upgrades auf Minor-Releases alle sechs Monate einplanen.

## 2. LLM-Integration: Spring AI vs. LangChain4j vs. Anbieter-SDKs

Anforderungen aus Konzept/Karte: schema-treue strukturierte Ausgabe aus Java-Records, PDF-/Bild-Input, Anbieterwechsel, `null` statt erfundener Werte, Quellbezug je Position.

### Spring AI 2.1

- `.entity(Record.class)` erzeugt aus dem Record ein JSON Schema und deserialisiert die Antwort. Standardmäßig wird das Schema nur in den Prompt geschrieben („The default `.entity(...)` call has no guarantees“) ([structured-output.adoc](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-docs/src/main/antora/modules/ROOT/pages/api/structured-output.adoc)).
- `spec.useProviderStructuredOutput()` (oder global `AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT`) schickt das Schema als API-Feld an den Anbieter; „The provider's runtime enforces conformance“. Unterstützt: OpenAI, Anthropic, Google GenAI, Mistral, Ollama (modellabhängig). Nicht unterstützte Modelle fallen stillschweigend auf den Prompt-Weg zurück. Bekannte Grenzen: `$ref`, tief verschachtelte Arrays, `anyOf/oneOf`, Regex, rekursive Typen; OpenAI akzeptiert kein Top-Level-Array (Wrapper-Record nötig) ([native.adoc](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-docs/src/main/antora/modules/ROOT/pages/api/structured-output/native.adoc)).
- `spec.validateSchema()` validiert die Antwort gegen JSON Schema Draft 2020-12 und wiederholt den Aufruf mit der konkreten Fehlermeldung (Standard 3 Versuche); Token-Verbrauch wird über alle Versuche kumuliert. Kombinierbar mit `useProviderStructuredOutput()` ([validation.adoc](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-docs/src/main/antora/modules/ROOT/pages/api/structured-output/validation.adoc)).
- Multimodalität über `Media` an der `UserMessage`. Das Anthropic-Modul nimmt explizit PDFs entgegen (`new Media(new MimeType("application","pdf"), resource)`) und unterstützt die **Anthropic Citations API** mit seitengenauen Zitaten für PDFs ([anthropic-chat.adoc](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-docs/src/main/antora/modules/ROOT/pages/api/chat/anthropic-chat.adoc), [multimodality.adoc](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-docs/src/main/antora/modules/ROOT/pages/api/multimodality.adoc)).
- Spring AI 2.1 baut seine Anthropic-/OpenAI-Anbindung auf den offiziellen SDKs auf (`anthropic-sdk.version` 3.8.0, `openai-sdk.version` 4.101.0 im [pom.xml](https://github.com/spring-projects/spring-ai/blob/v2.1.0/pom.xml)).

### LangChain4j 1.24

- JSON-Schema-Unterstützung über `ResponseFormat`/`JsonSchema` und AI Services; `BigDecimal` wird auf `JsonNumberSchema` abgebildet; Felder sind standardmäßig **optional**, Pflichtfelder brauchen `@JsonProperty(required = true)`; `@Description` steuert Feldbeschreibungen ([structured-outputs.md @ 1.24.0](https://github.com/langchain4j/langchain4j/blob/1.24.0/docs/docs/tutorials/structured-outputs.md)).
- Laut Fähigkeitstabelle unterstützen Anthropic, OpenAI, Gemini u. a. JSON Schema; als Input-Modalitäten führt die Tabelle für Anthropic nur „text, image“, während die Anthropic-Seite `PdfFileContent` dokumentiert ([language-models/index.md](https://github.com/langchain4j/langchain4j/blob/1.24.0/docs/docs/integrations/language-models/index.md), [anthropic.md](https://github.com/langchain4j/langchain4j/blob/1.24.0/docs/docs/integrations/language-models/anthropic.md)). Die Doku ist hier uneinheitlich (Fließtext des Structured-Output-Tutorials nennt Anthropic nicht).
- Einen eingebauten Schema-Validierungs- und Selbstkorrektur-Loop wie Spring AIs `validateSchema()` fand ich in der Doku nicht; er müsste selbst gebaut werden.
- Stärkste Wahl, falls man Quarkus nimmt (quarkus-langchain4j).

### Offizielle Anbieter-SDKs (Anthropic 3.12, OpenAI 4.111, Google GenAI 2.6)

- Volle, sofortige Feature-Abdeckung je Anbieter, aber jeder Anbieter hat eine eigene API. Der „austauschbare Adapter“ müsste komplett selbst geschrieben werden (Schema-Erzeugung, Media-Mapping, Retry).

**Empfehlung: Spring AI 2.1, gekapselt hinter einem eigenen fachlichen Port** (z. B. `InvoiceExtractor.extract(Document) -> ExtractionResult`). Standardaufruf `entity(ExtractedInvoice.class, spec -> spec.useProviderStructuredOutput().validateSchema())`. Der Port schützt vor Framework-Churn; Spring AI liefert Anbieterwechsel per Konfiguration. Für Spezialfeatures (z. B. Citations) kann ein einzelner Adapter direkt auf das Anbieter-SDK greifen, ohne den Port zu ändern.

**Trade-offs und Hinweise:**
- Native Schema-Erzwingung ist nur *teilweise* portabel; das Schema für `ExtractedInvoice` deshalb flach halten (keine Rekursion, keine Polymorphie, Top-Level-Objekt mit `items`-Liste) und pro Anbieter in Golden-Tests prüfen (offener Punkt „Teststrategie“).
- Geldbeträge im LLM-Schema als **String** (z. B. `"29.00"`) statt JSON-Number transportieren und erst im Backend deterministisch in `BigDecimal` parsen/validieren. So entstehen keine Fließkommarundungen in der Deserialisierungskette und das Konzeptprinzip „Berechnungen deterministisch im Backend“ bleibt gewahrt. (Eigene Ableitung, nicht aus einer Quelle.)
- `null` für unbekannte Werte: nullable Felder ausdrücklich im Record/Schema erlauben und im Prompt verlangen; Schema-Erzwingung allein verhindert kein Erfinden.
- Quellbezug: Anthropic Citations liefern bei PDFs nur **Seitenebene**. Für die Hervorhebung in der Prüfansicht ist zeilengenauer Bezug nötig, siehe Abschnitt 5.

## 3. Hintergrundverarbeitung

Anforderung: Extraktion (Sekunden bis Minuten pro Rechnung) asynchron, mit Retry und Idempotenz, ohne Zusatzinfrastruktur.

| Kriterium | JobRunr 9 (OSS) | db-scheduler 17 | Spring Modulith Event Publication Registry 2.2 |
|---|---|---|---|
| Speicher | eigene Tabellen in Postgres | **eine** Tabelle | eine Tabelle (JPA/JDBC) |
| Retry | Standard 10 Versuche, exponentielles Backoff (`3^n` s), per `RetryFilter` konfigurierbar ([RetryFilter.java](https://github.com/jobrunr/jobrunr/blob/v9.0.5/core/src/main/java/org/jobrunr/jobs/filters/RetryFilter.java)) | `onFailure`-Handler je Task; Standard: One-Time-Tasks nach 5 min erneut; Max-Retry/Backoff als Beispiele; `onDeadExecution` für abgestürzte Läufe ([README](https://github.com/kagkarlsson/db-scheduler)) | Fehlgeschlagene Publikation bleibt als `FAILED` stehen; Resubmit per API oder beim Neustart (`republish-outstanding-events-on-restart`); Staleness-Monitor ([events.adoc](https://github.com/spring-projects/spring-modulith/blob/2.2.0/src/docs/antora/modules/ROOT/pages/events.adoc)) |
| Spring Boot 4 | `jobrunr-spring-boot-4-starter` | `db-scheduler-spring-boot-4-starter` | nativ |
| Dashboard | ja (OSS-Dashboard) | nein (Community-UI separat) | nein |
| Lizenz | LGPL-3.0 (OSS) / kommerziell (Pro) ([License.md](https://github.com/jobrunr/jobrunr/blob/master/License.md)) | Apache-2.0 | Apache-2.0 |

**Empfehlung: JobRunr 9 (OSS) auf derselben PostgreSQL.** Retry mit Backoff und ein Dashboard („welche Rechnungen hängen?“) gibt es ohne Eigenbau; das passt zur Konzeptfrage „Welche Rechnungen wurden noch nicht vollständig verarbeitet?“. Für den Aufruf aus der Fachlogik einen Job mit nur der `invoiceId` einreihen (`BackgroundJob.enqueue(() -> extractionService.process(invoiceId))`); der Zustand bleibt in der Fachtabelle.

**Alternative:** db-scheduler, falls man die LGPL meiden oder Infrastruktur minimal halten will (eine Tabelle, Apache-2.0); Retry-Politik und Statusübersicht sind dann selbst zu bauen. Spring Modulith Events eignen sich ergänzend für modulübergreifende Folgeschritte (z. B. „Rechnung freigegeben → Preise historisieren“), nicht als primäre Job-Queue.

**Idempotenz (unabhängig vom Werkzeug):** Alle drei garantieren nur „mindestens einmal“. Daher:
- Dublettenschutz am Eingang über den SHA-256-Hash der Datei (Unique-Constraint, Konzept 4.4).
- Verarbeitungsstatus an der Rechnung (z. B. `UPLOADED → EXTRACTING → NEEDS_REVIEW → APPROVED`) und Übergänge per bedingtem Update/optimistischem Locking; ein Job, der eine Rechnung nicht im erwarteten Status findet, beendet sich ohne Wirkung.
- Extraktionsergebnis als neuen Versuch speichern (nicht überschreiben), Preis-Historisierung erst bei Freigabe in derselben Transaktion.
- LLM-Fehler (Rate Limit, 5xx) über Job-Retry abfangen; Schemafehler über `validateSchema()` innerhalb eines Versuchs.

## 4. Persistenz, Migrationen, Geldbeträge

**Befunde**

- Hibernate ORM 7.4 und Spring Data JPA sind der Standardweg in Spring Boot 4. jOOQ 3.21 ist für PostgreSQL in der Open-Source-Edition nutzbar (Lizenz laut jOOQ dual: Apache-2.0 für OSS-Datenbanken, kommerziell für proprietäre; GitHub weist sie als „NOASSERTION“ aus), braucht aber Codegenerierung aus dem Schema.
- Flyway 13.13 (2026-11-19) wird deutlich häufiger veröffentlicht als Liquibase (5.0.4 vom 2026-08-20) ([Flyway](https://github.com/flyway/flyway/releases), [Liquibase](https://github.com/liquibase/liquibase/releases)). Beide werden von Spring Boot automatisch ausgeführt.
- db-scheduler und JobRunr unterstützen PostgreSQL ausdrücklich.

**Empfehlung**
- **PostgreSQL** im Docker Compose (auch für Jobs und Event-Registry, keine zweite Datenbank).
- **Spring Data JPA / Hibernate 7** für die Aggregate (Invoice mit InvoiceItems, NormalizedIngredient, Recipe, Dish). Für spätere Auswertungen (Preisverläufe, Margen über viele Gerichte) sind native SQL-/JdbcClient-Abfragen oder punktuell jOOQ ausreichend; ein kompletter jOOQ-Stack lohnt sich bei diesem CRUD-lastigen Kern nicht.
- **Flyway** mit reinen SQL-Migrationen (lesbar, gut reviewbar; SQL-first passt zu Postgres-Features wie `numeric`, `jsonb` für Rohextraktion).
- **Geld:** `BigDecimal` in Java, `numeric(19,4)` für Beträge und `numeric(19,6)` für normalisierte Einheitspreise (z. B. €/g); Währung fest EUR, daher keine Money-Bibliothek (JSR 354) nötig. Rundung nur an definierten Stellen und mit explizitem `RoundingMode.HALF_UP` bzw. `HALF_EVEN` (in einem ADR festlegen); keine `double`-Werte in Fachlogik; `BigDecimal` immer mit `compareTo` statt `equals` vergleichen (Skala). Die Rohwerte der Rechnung (Originalbetrag als String/Dezimal wie gedruckt) zusätzlich speichern (Konzept: Rohdaten behalten).

**Trade-offs:** JPA bringt Lazy-Loading- und Dirty-Checking-Fallen mit; durch kleine Aggregate und explizite Fetch-Queries beherrschbar. jOOQ wäre typsicherer für SQL, kostet aber Codegen im Build.

## 5. Frontend, gemessen an der Prüfansicht

Prüfansicht = Original-PDF/Bild links, editierbare Rechnungspositionen rechts, Klick auf eine Position hebt ihre Quelle im Dokument hervor (und umgekehrt).

**Was die Hervorhebung technisch braucht (gilt für alle Frontends):**
1. Das Backend extrahiert bei PDFs mit Textschicht den Text **mit Koordinaten** (Apache PDFBox 3.0 liefert Glyphpositionen), nummeriert Zeilen/Blöcke (`page`, `lineId`, Bounding Box) und gibt dem LLM den Text mit diesen IDs.
2. Das LLM liefert pro Position die referenzierten `lineId`s (im Schema als Pflichtfeld). Das Backend prüft, dass die IDs existieren und der Text zu Menge/Preis passt.
3. Bei Scans/Fotos liefert OCR/Vision die Boxen; ohne Boxen fällt die Hervorhebung auf „Seite X“ zurück.
4. Das Frontend rendert das PDF mit **pdf.js** und legt halbtransparente Rechtecke in die Seitenebene.

Die Anthropic Citations API liefert für PDFs nur Seitenbezug und reicht daher nicht allein (siehe Abschnitt 2).

**Vergleich**

| Option | Eignung für die Prüfansicht |
|---|---|
| **Angular 22 + ngx-extended-pdf-viewer 32** | Ausgereifter, aktiv gepflegter pdf.js-Wrapper (Release 2026-11-16, Apache-2.0) mit Zugriff auf Seitenereignisse und eigene Ebenen; Reactive Forms / Signals für die editierbare Positionstabelle; Angular-Vorkenntnis. |
| React 19 + react-pdf 11 | Technisch gleichwertig (react-pdf ist ein schlanker pdf.js-Wrapper, Overlays selbst bauen); kein Vorkenntnisbonus. |
| Vaadin 25 | Java-only, gute Grids; ein PDF-Viewer mit Koordinaten-Overlays erfordert aber eine eigene Web-Component mit pdf.js, also doch JS, plus serverseitiger UI-Zustand. |
| Thymeleaf + htmx 4 | Für Listen/Formulare sehr einfach, aber die Prüfansicht (synchrones Hervorheben, Inline-Edit vieler Zeilen, Live-Summenprüfung) ist clientseitig-interaktiv; man landet bei viel handgeschriebenem JS um pdf.js herum. |

**Empfehlung: Angular 22 als SPA mit ngx-extended-pdf-viewer** (alternativ direkt pdf.js, falls der Wrapper beim Overlay im Weg ist), REST/JSON-API aus Spring Boot, Typen per OpenAPI generieren. Auslieferung im selben Container (statische Dateien im Boot-Jar) oder als eigener Nginx-Container in Docker Compose. Ohne Logins entfällt Auth-Komplexität.

**Trade-offs:** Zwei Toolchains (Maven/Gradle + npm) und eine API-Grenze; dafür klare Trennung und die passende Werkzeugklasse für die anspruchsvollste Ansicht. Wer ein reines Java-Projekt will, nimmt Vaadin und kapselt pdf.js in einer Web-Component; die Prüfansicht wird dort aber nicht einfacher.

## Offene Punkte / nicht verifiziert

- Java-25-LTS-Status nicht gegen openjdk.org geprüft (Seite per Fetch blockiert); die Spring-AI-Baseline (Java 17) ist belegt.
- spring.io-Supporttabellen (genaue OSS-Enddaten je Boot-Version) und die gerenderten Doku-Seiten von docs.spring.io, docs.langchain4j.dev, jobrunr.io waren per Fetch blockiert; zitiert wurde stattdessen der Doku-Quelltext in den jeweiligen GitHub-Repos zum genannten Release-Tag.
- jOOQ-Lizenzbedingungen für PostgreSQL vor Einsatz im LICENSE-Text gegenprüfen.
- Ob das gewählte Modell zeilen-IDs zuverlässig referenziert, ist eine empirische Frage für die Golden-Tests gegen den synthetischen Korpus.
