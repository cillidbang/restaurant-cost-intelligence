# Restaurant Cost Intelligence – Spezifikation Phase 1–3

Stand: 22.11.2026. Diese Spezifikation fasst die Entscheidungen der [Wayfinder-Karte](https://github.com/cillidbang/restaurant-cost-intelligence/issues/1) zusammen. Verbindliche Begriffe stehen in [`GLOSSARY.md`](../../GLOSSARY.md), begründete Grundsatzentscheidungen in [`docs/adr/`](../adr/). Bei Widersprüchen gilt: ADR vor Spezifikation vor Ausgangskonzept ([`docs/konzept.md`](../konzept.md)).

Anforderungen sind nummeriert (`FR-…`, `NFR-…`), damit Umsetzungs-Issues sich darauf beziehen können.

---

## 1. Ziel

Ein lokal betriebenes System für **ein** Restaurant, das Lieferantenbelege per KI ausliest, nach Prüfung und Freigabe daraus normalisierte Einkaufspreise je Zutat bildet und damit Rezept- und Gerichtskosten kalkuliert.

Phase 1–3 beantworten aus dem Konzept:

| Frage | Antwort im System |
|---|---|
| Was kostet ein Gericht aktuell, wie hoch ist der Wareneinsatz? | Gerichtskalkulation (§ 8) |
| Welche Zutaten sind teurer geworden? | Preishistorie je Zutat mit Veränderung zum Vorzeitraum (§ 7, FR-PRC-6) |
| Was darf eine Zutat maximal kosten? | Preisschwelle je Zutat und Gericht aus der Ziel-Wareneinsatzquote (FR-RCP-9) |
| Welcher Lieferant war zuletzt günstiger? | Preis je Supplier an der Zutat (FR-PRC-5) |
| Welche Rechnung enthält ungewöhnliche Preise? | Prüfbefund „Auffälliger Preis“ (§ 6.4) |
| Welche Rechnungen sind nicht vollständig verarbeitet / müssen geprüft werden? | Eingangsliste mit Befunden (§ 9.1) |

„Welche Gerichte verlieren an Marge?“ beantwortet die Kalkulation nur als aktuellen Stand; Verläufe und Warnungen kommen mit Phase 4.

## 2. Rahmen

- **Betrieb:** lokal per Docker Compose, eine Instanz, ein Restaurant, **keine Logins**, Bedienung im Browser am Desktop.
- **Volumen:** ca. 30–100 Belege/Monat. Genauigkeit geht vor Durchsatz und Kosten.
- **Sprache:** Oberfläche und Doku Deutsch, Code-Bezeichner Englisch, Begriffe nach Glossar.
- **LLM:** Claude Opus 5.5 über die Claude API (ADR 0006), Effort `high`, hinter eigener Schnittstelle austauschbar.

## 3. Umfang

**Im Umfang:** Beleg-Upload (Rechnung, Gutschrift, Kassenbon), Extraktion aus ZUGFeRD/Factur-X, Text-PDF, Scan und Foto; Prüfansicht und Freigabe; Supplier-Stammdaten; Zutaten, Aliase, Gebinde, Umrechnungsregeln; Preishistorie und Kalkulationspreis; Rezepte, Grundrezepte, Gerichte (auch Getränke) und ihre Kalkulation; Änderungsprotokoll; Backup.

**Out of scope** (siehe Karte): Alerts (Phase 4) und Dashboard (Phase 5) inkl. Preisgrenzen je Zutat; Logins, Mandanten, Cloud-Betrieb; Zahlungsverwaltung, Mahnwesen, DATEV; Pfandkonto; wählbare Beilagen/Gerichtsvarianten; Fehlproduktion, Verderb, Inventur, Lager, Bestellvorschläge, Kassen-/Warenwirtschaftsintegration; Auftrennen/Zusammenführen von Dateien; eigene Getränkelogik (ADR 0003).

---

## 4. Architektur

Spring Boot 4.2 (Java 25), Spring AI 2.1, JobRunr 9 auf PostgreSQL, JPA/Hibernate 7, Flyway, Angular 22 mit ngx-extended-pdf-viewer. Modularer Monolith mit Spring Modulith (ADR 0005).

| Modul | Verantwortung | Kern der Schnittstelle |
|---|---|---|
| `documents` | Beleg, Upload, Dubletten, Status, Verarbeitungsjob, Prüfentwurf, Freigabe, Revisionen, Gutschrift-Verknüpfung | `upload`, `editDraft`, `approve`, `reject`, `reprocess` |
| `suppliers` | Supplier-Stammdaten, Erkennung, Zusammenführen | `identify(header) → Treffer/Vorschlag`, CRUD, `merge` |
| `extraction` | Formaterkennung, PDFBox/Tesseract/Mustang, LLM Stufe A, Herkunft, Injection-Erkennung, Prompts und Schema (versioniert) | `extract(StoredFile) → ExtractionResult` |
| `matching` | Alias-Lookup, LLM Stufe B | `match(supplierId, lines) → Zuordnungsvorschläge` |
| `checks` | alle Prüfregeln, **reine Funktion ohne DB** | `check(Entwurf, Kontext) → Prüfbefunde` |
| `ingredients` | Zutaten, Aliase, Gebinde, Basiseinheit, Umrechnungsregeln, Grundmenge | CRUD, `findAlias`, `toBaseQuantity` |
| `prices` | Preisdatensätze, effektiver/normalisierter Preis, Kalkulationspreis | `record(Revision)`, `supersede(Revision)`, `calculationPrice(Zutat, Stichtag)` |
| `recipes` | Rezepte, Versionen, Gerichte, Kalkulation | CRUD, `costOf(Gericht)` |

Querschnitt: Änderungsprotokoll (`audit`), Einstellungen jeweils im nutzenden Modul.

- **NFR-ARC-1** Abhängigkeiten nur: `documents` → `suppliers`, `extraction`, `matching`, `checks`, `ingredients`, `prices`; `matching` → `ingredients`, `suppliers`; `recipes` → `prices`, `ingredients`. `ApplicationModules.verify()` im Build.
- **NFR-ARC-2** Freigabe schreibt Preisdatensätze synchron in derselben Transaktion (ADR 0005). Events nur, wo Verzögerung unschädlich ist.
- **NFR-ARC-3** Seams mit zwei Adaptern: `LlmClient` (Claude; Aufzeichnung/Wiedergabe), `FileStore` (Dateisystem; In-Memory), `Clock` (System; fest). Tesseract, PDFBox, Mustang ohne Seam.
- **NFR-ARC-4** REST/JSON mit OpenAPI (springdoc); Angular-Client generiert. Angular-Bundle im Spring-Boot-JAR, ein App-Container.
- **NFR-ARC-5** Zahlen nach ADR 0007: `BigDecimal`, Beträge `numeric(19,4)`, Mengen und Preise je Basiseinheit `numeric(19,6)`, `HALF_UP`, Rundung erst beim Speichern/Anzeigen.

## 5. Domänenmodell

Felder sind fachlich benannt; Typen: `Money` = numeric(19,4), `Qty`/`UnitPrice` = numeric(19,6).

**Supplier** – `name`, `normalizedName`, `vatId?`, `taxNumber?`, `ibans[]`, `address?`.

**StoredFile** – `sha256` (eindeutig), `originalName`, `mimeType`, `size`, `uploadedAt`. Ablage inhaltsadressiert `files/ab/cd/<sha256>.<ext>`, unveränderlich, nie gelöscht.

**PurchaseDocument (Beleg)** – `file` (1:1), `documentType` `INVOICE|CREDIT_NOTE|RECEIPT`, `status` `UPLOADED|PROCESSING|IN_REVIEW|APPROVED|REJECTED|FAILED`, `progressStep?`, `failureMessage?`, `sourceFormat` `XML|TEXT_PDF|SCAN|PHOTO|XML_HEADER_ONLY`, `supplier?`, `documentNumber`, `documentDate`, `deliveryDate?`, `dueDate?`, `paymentTerms?`, `currency`, `totalNet`, `totalTax`, `totalGross`, `taxBreakdown[] {rate, net, tax}`, `referencedDocument?` (Gutschrift → Rechnung), `duplicateDecision?` `DISCARD|NOT_DUPLICATE`, `autoApproved`.

**ExtractionRun (Extraktionslauf)** – unveränderlich: `document`, `startedAt`, `model`, `promptVersion`, `schemaVersion`, `inputHash`, `rawResponse` (jsonb), `result` (jsonb, Zwischenformat § 6.2), `error?`.

**DocumentRevision (Revision)** – `document`, `number`, `state` `DRAFT|APPROVED|SUPERSEDED`, `approvedAt?`, `approvedBy` `USER|AUTO`, `fromRun`. Der **Prüfentwurf** ist die Revision im Zustand `DRAFT`. Je Beleg höchstens ein `DRAFT`.

**LineItem (Belegposition)** – `revision`, `position`, `articleNumber?`, `rawDescription`, `quantity`, `rawUnit?`, `packageCount?`, `packageContent?`, `packageUnit?` (`g|kg|ml|l|Stück`), `netUnitPrice?`, `netTotalPrice?`, `grossUnitPrice?`, `grossTotalPrice?`, `taxRate`, `netDerived` (Kassenbon), `kind` `GOODS|DEPOSIT|DEPOSIT_RETURN|DISCOUNT|FEE|NON_FOOD`, `discountTarget?` (Zeilenrabatt → Position), `discountTargetConfirmed`, `ingredient?`, `assignmentSource` `ALIAS|LLM_PROPOSAL|USER`, `newIngredientProposal?` {name, baseUnit, conversion?}, `creditKind?` `RETURN|PRICE_REDUCTION`, `originLineItem?` (Gutschrift), `sourceLineIds[]`, `sourcePage?`, `sourceText?`, `bbox?`, `sourceVerified`.

**Acknowledgement** – bestätigte Befunde: `revision`, `lineItem?`, `code`, `kind` `PRINTED_AMOUNT_VALID|PRICE_OK|WARNING_SEEN`, `at`. Befunde selbst werden nicht gespeichert, sondern bei jeder Änderung durch `checks` neu berechnet.

**Ingredient (Zutat)** – `name` (eindeutig), `baseUnit` `KG|L|PIECE` (änderbar nur ohne Preisdatensätze), `densityKgPerL?`, `pieceWeightKg?`.

**IngredientAlias (Alias)** – `supplier`, `articleNumber?`, `normalizedDescription`, `ingredient`, `packageCount?`, `packageContent?`, `packageUnit?`. Eindeutig je (`supplier`, `articleNumber`) bzw. (`supplier`, `normalizedDescription`) ohne Artikelnummer.

**PurchasePrice (Preisdatensatz)** – `ingredient`, `supplier`, `lineItem`, `revision`, `priceDate`, `baseQuantity` (Qty, negativ bei Retoure, 0 bei Preisnachlass), `effectiveAmount` (Money, negativ bei Preisnachlass/Retoure), `normalizedPrice` (UnitPrice, null bei Preisnachlass), `supersededAt?`.

**Recipe / RecipeVersion / RecipeComponent** – Rezept `name`; Version `number`, `validFrom`, `yieldQuantity`, `yieldUnit` `KG|L|PIECE|PORTION`; Bestandteil genau eins von `ingredient`/`baseRecipe`, `quantity`, `unit` (`g|kg|ml|l|Stück|Portion`), `usablePercent` (Standard 100).

**Dish (Gericht)** – `name`, `recipe` (Ausbeute 1 Portion), `grossPrice`, `vatRate` (Vorbelegung 7 % Speise, 19 % Getränk; vom Nutzer bestätigt), `category` `FOOD|DRINK`, `targetCostRatio?`.

**AuditEvent** – append-only: `at`, `action`, `objectType`, `objectId`, `before?`, `after?` (jsonb), `actor` `USER|SYSTEM|LLM`, `reason?`.

**Settings** – `autoApprovalEnabled` (false), `priceWindowDays` (90), `targetCostRatio` (0,30), `priceOutlierThreshold` (0,30), `maxParallelJobs` (2).

## 6. Belegverarbeitung

### 6.1 Ablauf und Status

- **FR-DOC-1** Upload (Mehrfachauswahl, Drag & Drop) von PDF, JPG, PNG, XML. Synchron: SHA-256; bei vorhandenem Hash Ablehnung mit Verweis auf den Beleg (`DUPLICATE_FILE`). Sonst Datei speichern, Beleg `UPLOADED`, Job einplanen.
- **FR-DOC-2** JobRunr-Job (`PROCESSING`, höchstens `maxParallelJobs` gleichzeitig), Schritte mit Fortschrittstext: Format erkennen → Text mit Zeilen-IDs → Extraktion → Supplier erkennen → Zutaten zuordnen → Gutschrift verknüpfen → Prüfbefunde → `IN_REVIEW` (bzw. Auto-Freigabe, FR-DOC-9).
- **FR-DOC-3** Transiente Fehler (Timeout, Rate-Limit, HTTP 5xx): 3 Wiederholungen mit Backoff; danach `FAILED` mit lesbarer Meldung. Ungültige LLM-Antwort trotz Schema-Validierung zählt als Fehler.
- **FR-DOC-4** „Erneut verarbeiten“ in `IN_REVIEW` und `FAILED`: neuer Extraktionslauf, neuer Prüfentwurf ersetzt den alten; bei vorhandenen Korrekturen vorher Warnung.
- **FR-DOC-5** Eine Datei = ein Beleg; mehrere Seiten = ein Beleg. Erkennt die Extraktion mehrere Belege (`multipleDocumentsDetected`), blockierender Befund `MULTIPLE_DOCUMENTS`.
- **FR-DOC-6** Freigabe nur ohne blockierende Befunde. In einer Transaktion: Revision `APPROVED`, Beleg `APPROVED`, Preisdatensätze (§ 7), Aliase (FR-ING-4), Änderungsprotokoll. Optimistisches Locking; doppelte Freigabe ist wirkungslos.
- **FR-DOC-7** Ablehnen → `REJECTED`; keine Preise, keine Aliase. Angelegte Zutaten bleiben.
- **FR-DOC-8** Korrektur nach Freigabe (ADR 0001): „Wiederöffnen“ erzeugt eine neue `DRAFT`-Revision als Kopie; bei deren Freigabe werden die Preisdatensätze der alten Revision mit `supersededAt` markiert (`prices.supersede`) und neue geschrieben; alte Revision `SUPERSEDED`.
- **FR-DOC-9** Auto-Freigabe (Schalter, Standard aus) nur wenn alle gelten: `INVOICE`; Quelle `XML` oder `TEXT_PDF`; Supplier mit mindestens einem manuell freigegebenen Beleg; keine blockierenden Befunde und keine Warnungen; jede Warenposition per Alias zugeordnet. Markierung `autoApproved`, eigene Liste.
- **FR-DOC-10** Dubletten nach Supplier + Belegnummer (andere Datei): blockierender Befund `DUPLICATE_INVOICE_NUMBER`, lösbar durch „verwerfen“ (→ `REJECTED`) oder „keine Dublette“.
- **FR-DOC-11** Gutschrift: Suche der freigegebenen Rechnung desselben Suppliers mit `referencedInvoiceNumber`; Zuordnung jeder Position zur Ursprungsposition über Artikelnummer, dann Bezeichnung; `creditKind` schlägt die Extraktion vor. Rechnung fehlt → `ORIGIN_MISSING` (blockierend, löst sich per Event bei deren Freigabe); Position nicht zuordenbar → `ORIGIN_LINE_UNMATCHED` (blockierend, manuelle Wahl).
- **FR-DOC-12** Kassenbon: nur Bruttowerte gedruckt; Netto berechnet das Backend aus Brutto und Steuersatz (`netDerived`), Info `GROSS_ONLY_PRICES`.

### 6.2 Extraktion

- **FR-EXT-1** Formatregel je Datei/Seite (Ticket #3): eingebettetes oder eigenständiges XML mit Profil BASIC/EN16931/EXTENDED/XRECHNUNG → Mustang, **kein LLM**. MINIMUM/BASIC WL → Kopf und Summen aus XML, Positionen über Text-/Bild-Pfad, Info `HEADER_ONLY_XML`; bei Abweichung gewinnt XML. PDF-Seite mit brauchbarer Textschicht → PDFBox-Text mit Zeilen-IDs (`[p2:L017] …`). Sonst Bild-Pfad: Vision-LLM, parallel Tesseract-Wortboxen. Text-Pfad besteht die Summenprüfung nicht → Seite zusätzlich als Bild.
- **FR-EXT-2** Zweistufig (ADR 0004). **Stufe A** liefert nur Gedrucktes im versionierten Zwischenformat: Kopf (Belegtyp, Supplier-Angaben inkl. USt-ID/IBAN, Nummer, Daten, Zahlungsbedingungen, Referenznummer, Summen, Steueraufstellung) und Positionen (Felder wie `LineItem` ohne Zuordnung, Beträge/Mengen als Strings, nicht Gedrucktes `null`) mit `sourceLineIds`, `kind`, `discountTarget`, `creditKind`; Belegebene `multipleDocumentsDetected`, `suspiciousInstructions`. Keine Zutatenliste im Prompt.
- **FR-EXT-3** Herkunft: Text-Pfad löst `sourcePage`, `sourceText`, `bbox` aus den Zeilen-IDs auf; Bild-Pfad bestätigt `sourceText` per Fuzzy-Match gegen Tesseract (`sourceVerified`); XML: `sourceText` = Positionsknoten.
- **FR-EXT-4** Structured Outputs mit Schema-Erzwingung und Validierung; Beträge erst im Backend nach `BigDecimal` geparst.
- **FR-EXT-5** Prompt-Injection: Belegtext als abgegrenzter, nicht vertrauenswürdiger Inhaltsblock; LLM ohne Tools. Unsichtbarer Text (Render-Mode unsichtbar, Farbe ≈ Hintergrund, Schrift < 2 pt, außerhalb der Seite) wird nicht ans LLM gegeben. Unsichtbarer Text, Phrasen-Heuristik (DE/EN) oder `suspiciousInstructions` → Warnung `PROMPT_INJECTION_TEXT`.

### 6.3 Zuordnung

- **FR-MAT-1** Supplier-Erkennung: USt-IdNr. exakt → IBAN exakt → normalisierter Name mit Ähnlichkeit ≥ 0,9. Kein Treffer → Info `NEW_SUPPLIER` mit Vorschlag aus dem Kopf, Bestätigung in der Prüfansicht. Bekannter Supplier mit unbekannter IBAN → Warnung `IBAN_CHANGED`.
- **FR-MAT-2** **Stufe B** je Warenposition: Alias über (Supplier, Artikelnummer), sonst (Supplier, normalisierte Bezeichnung). Treffer → Zutat und Gebindedefinition übernehmen (`ALIAS`). Ohne Treffer: ein LLM-Aufruf für alle offenen Positionen mit Zutatenliste (Name, Basiseinheit) → vorhandene Zutat (`LLM_PROPOSAL`) oder `newIngredientProposal`.
- **FR-MAT-3** Normalisierte Bezeichnung: Kleinschreibung, Leerzeichen und Satzzeichen vereinheitlicht.

### 6.4 Prüfbefunde

Schwere: `BLOCKING` sperrt die Freigabe, `WARNING` muss gesehen werden, `INFO` ist Hinweis. Kein numerischer Konfidenzwert (ADR 0004). Toleranzen sind Startwerte, am Korpus zu kalibrieren.

| Code | Bedingung | Schwere | Lösung |
|---|---|---|---|
| `LINE_TOTAL_MISMATCH` | \|Menge × Einzelpreis − Betrag\| > \|Menge\| × 0,005 € + 0,01 € | BLOCKING | Wert korrigieren oder „gedruckter Betrag gilt“ |
| `SUM_MISMATCH` | Σ Positionen ≠ Netto je Steuersatz (> 0,01 €) | BLOCKING | Positionen korrigieren |
| `TAX_ROUNDING_DEVIATION` | Netto × Satz ≠ Steuer, Abweichung ≤ 0,005 € × Positionen des Satzes | WARNING | sehen |
| `TAX_MISMATCH` | wie oben, Abweichung größer | BLOCKING | korrigieren |
| `GROSS_MISMATCH` | Netto + Steuer ≠ Brutto (> 0,01 €) | BLOCKING | korrigieren |
| `HEADER_MISSING` | Supplier, Belegnummer oder Datum fehlt | BLOCKING | ergänzen |
| `DUPLICATE_INVOICE_NUMBER` | FR-DOC-10 | BLOCKING | verwerfen / keine Dublette |
| `MULTIPLE_DOCUMENTS` | FR-DOC-5 | BLOCKING | ablehnen |
| `NO_INGREDIENT` | Warenposition ohne Zutat (auch unbestätigte neue Zutat) | BLOCKING | Zutat wählen/anlegen oder Positionsart ändern |
| `PACKAGE_CONTENT_MISSING` | Gebinde ohne Inhalt, kein Alias | BLOCKING | Inhalt eintragen |
| `CONVERSION_MISSING` | Grundmenge nicht in Basiseinheit umrechenbar | BLOCKING | Umrechnungsregel eintragen |
| `ORIGIN_MISSING`, `ORIGIN_LINE_UNMATCHED` | FR-DOC-11 | BLOCKING | Rechnung freigeben / Position wählen |
| `LLM_PROPOSAL` | Zuordnung per LLM-Vorschlag | WARNING | bestätigen oder ändern |
| `DISCOUNT_LINK_PROPOSED` | Zeilenrabatt-Verknüpfung unbestätigt | WARNING | bestätigen oder als Rechnungsrabatt |
| `SOURCE_NOT_VERIFIED` | Wert nicht in Quellzeile/OCR gefunden | WARNING | sehen/korrigieren |
| `PRICE_OUTLIER` | normalisierter Preis weicht > 30 % vom Kalkulationspreis ab | WARNING | „Preis stimmt“ |
| `IBAN_CHANGED` | FR-MAT-1 | WARNING | sehen |
| `PROMPT_INJECTION_TEXT` | FR-EXT-5 | WARNING | sehen |
| `NEW_SUPPLIER` | FR-MAT-1 | INFO | Supplier bestätigen |
| `INVOICE_DISCOUNT_DISTRIBUTED` | Rechnungsrabatt verteilt | INFO | – |
| `HEADER_ONLY_XML`, `GROSS_ONLY_PRICES` | FR-EXT-1, FR-DOC-12 | INFO | – |

- **FR-CHK-1** `checks` ist eine reine Funktion `check(Entwurf, Kontext)`; Kontext = Kalkulationspreise, bekannte Belegnummern des Suppliers, Supplier-IBANs, Acknowledgements.
- **FR-CHK-2** Befunde werden nach jeder Änderung am Entwurf neu berechnet.
- **FR-CHK-3** Bei „gedruckter Betrag gilt“ geht der gedruckte Positionsbetrag in die Preishistorie.

## 7. Preise

- **FR-PRC-1** Grundmenge = Menge × Gebindeanzahl × Gebindeinhalt (lose Ware: Menge), umgerechnet in die Basiseinheit (g→kg, ml→l; Gewicht↔Volumen über Dichte, Stück↔Gewicht über Stückgewicht). Gebindebezeichnungen (Kiste, Sack, Bund = 1 Stück …) sind keine Einheiten.
- **FR-PRC-2** Effektiver Betrag einer Warenposition = gedruckter Betrag + verknüpfte Zeilenrabatte + Anteil der Rechnungsrabatte desselben Steuersatzes (anteilig nach Betrag nach Zeilenrabatten; Rest nach ADR 0007). Gebühren, Pfand, Leergut, Non-Food nicht umgelegt (ADR 0002).
- **FR-PRC-3** Bei Freigabe je Warenposition ein Preisdatensatz: `effectiveAmount`, `baseQuantity`, `normalizedPrice = effectiveAmount / baseQuantity`, `priceDate` = Lieferdatum, sonst Belegdatum. Gutschrift: Retoure → Datensatz mit negativer Grundmenge und negativem Betrag zum Preis der Ursprungsposition; Preisnachlass → Datensatz mit Betrag < 0 und Grundmenge 0; beide mit `priceDate` der Ursprungsrechnung.
- **FR-PRC-4** Kalkulationspreis (Stichtag *t*) = Σ `effectiveAmount` / Σ `baseQuantity` über nicht ersetzte Datensätze mit `priceDate` in (*t* − `priceWindowDays`, *t*], über alle Supplier. Keine Datensätze im Fenster → letzter bekannter normalisierter Preis, markiert „veraltet“. Keine Datensätze → kein Preis.
- **FR-PRC-5** Je Zutat zusätzlich: letzter Preis, letzter Preis je Supplier.
- **FR-PRC-6** Preishistorie je Zutat als Liste und Verlaufsdiagramm; Veränderung des Kalkulationspreises gegenüber dem vorigen Zeitfenster in %.
- **FR-PRC-7** Alle Preise netto.

## 8. Rezepte und Kalkulation

- **FR-RCP-1** Rezept mit Ausbeute (Menge in kg/l/Stück oder Portionen) und Bestandteilen (Zutat oder Grundrezept, Menge, Einheit, Verwertbarkeit %). Verschachtelung unbegrenzt; Zyklen beim Speichern abgelehnt.
- **FR-RCP-2** Jede Änderung erzeugt eine neue unveränderliche Rezeptversion mit `validFrom`; Gerichte nutzen die aktuelle Version.
- **FR-RCP-3** Kosten eines Zutatenbestandteils = (Menge in Basiseinheit / Verwertbarkeit) × Kalkulationspreis. Kosten eines Grundrezept-Bestandteils = Menge (in Ausbeute-Einheit, ggf. umgerechnet) × Rezeptkosten / Ausbeute.
- **FR-RCP-4** Gericht = Rezept mit Ausbeute 1 Portion, Bruttoverkaufspreis, fester MwSt-Satz. Nettoverkaufspreis = Brutto / (1 + Satz).
- **FR-RCP-5** Wareneinsatzquote = Rezeptkosten / Nettoverkaufspreis; Deckungsbeitrag I = Nettoverkaufspreis − Rezeptkosten.
- **FR-RCP-6** Fehlt einer Zutat der Preis oder eine Umrechnungsregel: Kalkulation „unvollständig“ mit Teilsumme und Liste; Quote nur mit Warnhinweis. Veraltete Preise markiert, Kalkulation bleibt vollständig.
- **FR-RCP-7** Berechnung bei jeder Abfrage, nichts gespeichert (Stichtag = heute).
- **FR-RCP-8** Ziel-Wareneinsatzquote systemweit, je Gericht überschreibbar; Gerichteliste mit Ampel (über Ziel rot).
- **FR-RCP-9** Preisschwelle je Zutat und Gericht: p\* = p + (Ziel × Netto − Kosten) / q, wobei q die effektive Einkaufsmenge der Zutat je Portion inkl. Grundrezepten und Verwertbarkeit ist. Angezeigt als „Ziel verfehlt ab x €/Basiseinheit“.
- **FR-RCP-10** Getränke sind Gerichte der Kategorie `DRINK` (ADR 0003).

## 9. Oberfläche

### 9.1 Eingang

- **FR-UI-1** Eingangsliste: zuerst Belege mit blockierenden Befunden, dann mit Warnungen, dann freigabebereite, je ältester Upload zuerst. `PROCESSING` ausgegraut mit Fortschrittstext (Polling alle 2 s), `FAILED` mit Meldung und „Erneut verarbeiten“. Eigene Liste „automatisch freigegeben“.
- **FR-UI-2** Nach Freigabe/Ablehnung automatisch zum nächsten Beleg.

### 9.2 Prüfansicht (Prototyp: Branch `prototype/pruefansicht`, Varianten B und A)

- **FR-UI-3** Standard „Befund für Befund“: Kopfzeile (Supplier, Nummer, Datum, Fälligkeit, Belegtyp) per Klick bearbeitbar; je offenem Befund eine Karte mit Schwere, Erklärung, Ausschnitt des Originals (Bounding-Box der Quellzeilen + Tabellenkopf; bei Kopf-/Summenbefunden der Bereich), Kennzahlen (Menge, Grundmenge, effektiver Betrag, €/Basiseinheit vs. Kalkulationspreis), Aktionen. Reihenfolge: Dublette, blockierend, Warnungen. „Später“ stellt zurück. Positionen ohne Befund eingeklappt. Fortschrittsbalken.
- **FR-UI-4** Tastatur: `1`–`4` Aktionen, `S` später, `O` ganzes Original (Seitenpanel mit Markierung), `F` freigeben, `N` nächster Beleg.
- **FR-UI-5** Umschaltbare Ansicht „Alle Positionen“: Original (pdf.js) links, editierbare Tabelle rechts (Positionsart, Menge, Preis, Betrag, Zutat, €/Basis); Zeilenklick markiert die Quellzeile und zeigt Befunde mit Aktionen. Positionen hinzufügen/löschen möglich.
- **FR-UI-6** „Alle Vorschläge übernehmen“: bestätigt LLM-Zuordnungen und Rabattverknüpfungen, nie neue Zutaten oder blockierende Befunde.
- **FR-UI-7** Neue Zutat: Vorschlag übernehmen (Name/Basiseinheit änderbar, ggf. Umrechnungsregel), ähnlich benannte vorhandene Zutaten werden vorher angezeigt; angelegt sofort beim Bestätigen.
- **FR-UI-8** Freigabe mit ungesehenen Warnungen: eine Rückfrage mit Liste; „Ja“ speichert `WARNING_SEEN` und protokolliert.
- **FR-UI-9** Alle Belegtexte nur escaped anzeigen.

### 9.3 Stammdaten und Kalkulation

- **FR-UI-10** Belegarchiv: Suche nach Supplier, Nummer, Zeitraum, Status; Original jederzeit abrufbar; Revisionen und Verlauf.
- **FR-UI-11** Zutaten: Liste mit Kalkulationspreis, Veränderung, „veraltet“; Detail mit Preishistorie, Preis je Supplier, Aliasen (bearbeiten/löschen), Umrechnungsregel; Löschen nur unbenutzt.
- **FR-UI-12** Supplier: Liste, Detail mit Belegen und Aliasen, Bearbeiten, Zusammenführen (Belege, Aliase, Preise wandern; Quelle gelöscht).
- **FR-UI-13** Rezepte/Grundrezepte: Editor mit Bestandteilen, Live-Kosten, Versionsliste.
- **FR-UI-14** Gerichte: Liste mit Rezeptkosten, Quote (Ampel gegen Ziel), DB I, Vollständigkeit; Detail mit Kostenaufschlüsselung je Bestandteil und Preisschwellen.
- **FR-UI-15** Einstellungen (§ 5 Settings) und Änderungsprotokoll (global, filterbar; Reiter „Verlauf“ an Beleg, Zutat, Supplier).

## 10. Änderungsprotokoll

- **FR-AUD-1** Append-only, nie geändert oder gelöscht. Protokolliert: Upload, Extraktionsläufe, jede Feldänderung im Prüfentwurf, Befund-Auflösungen und Acknowledgements, Freigabe/Auto-Freigabe/Ablehnung/Wiederöffnen, Alias anlegen/überschreiben/löschen, Zutat und Umrechnungsregel anlegen/ändern/löschen, Supplier anlegen/ändern/zusammenführen, neue Rezeptversion, Einstellungsänderungen.
- **FR-AUD-2** Aus den Feldkorrekturen wird die Korrekturquote je Feld und Formatklasse berechnet und in den Einstellungen angezeigt.

## 11. Qualität und Tests

- **NFR-TST-1** `checks`-Tests gegen die `expectedFindings` aller Korpusdateien (`testdata/`).
- **NFR-TST-2** Golden-Tests der Extraktion in jedem Build mit aufgezeichneten LLM-Antworten (je Dokument + Prompt-/Schema-Version); feldweiser Vergleich mit `expected.json`.
- **NFR-TST-3** Live-Golden-Lauf (Maven-Profil `golden-live`) vor jedem Prompt-, Schema- oder Modellwechsel; erzeugt neue Aufzeichnungen und Bericht.
- **NFR-TST-4** Metriken je Formatklasse (XML, Text-PDF, Scan/Foto, Kassenbon): Feldgenauigkeit, Positions-Recall/Precision, Positionsart, Zutatenzuordnung, Befund-Precision/Recall. Baseline in `testdata/baseline.json`; keine Metrik darf sich verschlechtern. Startziel Beträge/Mengen/Steuersätze: 100 % bei XML und Text-PDF, ≥ 98 % bei Scan/Foto; Recall der Rechenbefunde 100 %.
- **NFR-TST-5** Integrationstests mit Testcontainers (PostgreSQL), echte Tesseract/PDFBox/Mustang; Modulith-Verifikation; wenige Playwright-E2E-Tests (Befund lösen, Zutat anlegen, freigeben).
- **NFR-TST-6** Echte Rechnungen nie im Repo; neue Sonderfälle als synthetische Korpusdatei (Generator deterministisch).
- **NFR-QLT-1** Alle wirtschaftlichen Berechnungen sind ohne LLM aus gespeicherten Daten reproduzierbar.

## 12. Betrieb und Sicherheit

- **NFR-OPS-1** Docker Compose: `app`, `postgres`, `backup`. Datei-Volume und DB-Volume getrennt.
- **NFR-OPS-2** Backup nächtlich: `pg_dump` + Kopie des Datei-Volumes in einen konfigurierbaren Host-Ordner; 14 tägliche, 12 monatliche Stände; Restore-Skript, im Test einmal durchgespielt. Die App ist nicht das gesetzliche Belegarchiv.
- **NFR-SEC-1** API-Schlüssel nur als Umgebungsvariable des App-Containers, nie im Frontend. App bindet standardmäßig nur an `localhost`.
- **NFR-SEC-2** LLM: geschäftlicher Claude-API-Account, DPA mit SCC (ADR 0006); Eintrag im Verzeichnis der Verarbeitungstätigkeiten. Ausweg Bedrock EU dokumentiert.
- **NFR-SEC-3** Belegtexte sind nicht vertrauenswürdig (FR-EXT-5, FR-UI-9).

## 13. Offene Annahmen

Vor bzw. während der Umsetzung zu bestätigen:

1. Toleranzen der Prüfregeln, Schwelle „auffälliger Preis“ 30 %, Namensähnlichkeit 0,9, Genauigkeitsziele: Startwerte, nach dem ersten Live-Golden-Lauf kalibrieren.
2. Spring-Modulith-Version passend zu Boot 4.2; PDFBox-Version mit Mustang angleichen.
3. Ob Anthropic DPF-zertifiziert ist (für ADR 0006 nicht nötig, SCC genügen); EU-Verfügbarkeit von Opus 5.5 auf Bedrock erst bei Bedarf prüfen.
4. Text-Qualitätstest (Zeichenmenge, Anteil kaputter Zeichen) für die Formatwahl am Korpus kalibrieren.

## 14. Abweichungen in der Umsetzung

Bei der Umsetzung (#18) bewusst anders gelöst, jeweils im PR begründet:

- **ZUGFeRD/Factur-X** (FR-EXT-1): eigener CII-Parser (PDFBox für den Anhang, XPath, XXE-sicher) statt Mustang; UBL-XRechnung wird nicht gelesen (→ Erfassung von Hand).
- **OCR** (FR-EXT-1/3): Tesseract über die Kommandozeile (TSV mit Wortboxen) statt Tess4J; im Docker-Image `tesseract-ocr-deu`.
- **LLM-Anbindung**: offizielle SDKs hinter dem Port `LlmClient` statt Spring AI (Ticket #4 ließ beides zu). Anbieter per `RCI_LLM_PROVIDER` wählbar: `anthropic` (Claude Opus 5.5, Standard) oder `openai` (GPT-6.2 Sol, Responses API mit strikten Structured Outputs – die Ausweichoption aus Ticket #4); Golden-Test-Aufzeichnungen und Baseline je Anbieter.
- **Einstellungen** (§ 5 Settings): in einer Tabelle mit kleiner Schnittstelle im offenen Modul `shared`, damit sie ohne Neustart änderbar sind; jedes Modul liest nur seine Schlüssel. `maxParallelJobs` bleibt Umgebungsvariable (`RCI_MAX_PARALLEL_JOBS`).
- **Supplier**: eigenes Modul `suppliers` (Ticket #16), Dateiablage als eigenes unterstes Modul `files`.

## 15. Umsetzungsreihenfolge (vertikale Schnitte)

Jeder Schnitt ist durchgehend benutzbar und testbar:

1. **Gerüst:** Repo-Struktur `backend/`/`frontend/`, Compose, Flyway, Modulith-Verifikation, CI, Angular-Shell, Änderungsprotokoll-Basis.
2. **Upload und Archiv:** FileStore, SHA-256-Dublette, Belegliste, Original anzeigen (FR-DOC-1, FR-UI-10).
3. **Zutaten und Supplier manuell:** CRUD, Basiseinheit, Umrechnungsregeln, Supplier-Zusammenführen (FR-UI-11/12).
4. **XML-Pfad bis Freigabe:** Mustang-Extraktion, Prüfentwurf, `checks` (Rechen- und Kopfregeln), Prüfansicht „Alle Positionen“, Freigabe mit Preisdatensätzen und Aliasen (Korpus 08).
5. **Preise:** Kalkulationspreis, Historie, Preis je Supplier, Rabattverteilung, Gutschriften (FR-PRC-*, FR-DOC-11).
6. **Rezepte und Gerichte:** Versionen, Grundrezepte, Kalkulation, Preisschwellen (§ 8).
7. **LLM Stufe A Text-PDF:** Zeilen-IDs, Herkunft, Aufzeichnungs-Adapter, Golden-Tests, Injection-Schutz.
8. **Stufe B Zuordnung:** Alias-Lookup, LLM-Vorschläge, neue Zutaten.
9. **Bild-Pfad:** Vision-LLM, Tesseract-Abgleich, Kassenbon, MINIMUM-Hybrid.
10. **Prüfansicht „Befund für Befund“**, Tastatur, „Alle Vorschläge übernehmen“, Eingangsliste-Sortierung.
11. **Revisionen, Auto-Freigabe, Backup, Korrekturquote.**
