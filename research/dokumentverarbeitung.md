# Research: Dokumentverarbeitung in Java (PDF-Text, OCR/Vision, ZUGFeRD)

> Ticket: [#3](https://github.com/cillidbang/restaurant-cost-intelligence/issues/3) · Stand: 2026-11-22 · Wegwerf-Branch, kein PR.
> Rahmen aus der Karte [#1](https://github.com/cillidbang/restaurant-cost-intelligence/issues/1): Java gesetzt, lokal per Docker Compose, ein Restaurant, Cloud-LLM erlaubt (austauschbar), ca. 30+ Rechnungen/Monat → **Genauigkeit vor Kosten/Durchsatz**.

## Kurzfassung (Empfehlung)

| Dokumenttyp | Pipeline | Bibliotheken | Herkunft (`sourcePage`/`sourceText`/Koordinaten) |
|---|---|---|---|
| **XRechnung / ZUGFeRD / Factur-X** (Profil BASIC, EN16931, EXTENDED, XRECHNUNG) | XML deterministisch parsen, **kein LLM** für Kopf/Positionen; LLM nur noch für Zutaten-Zuordnung | Mustangproject `library` 2.26.x (`ZUGFeRDInvoiceImporter`) | `sourceText` = XML-Ausschnitt der Position (`IncludedSupplyChainTradeLineItem` bzw. UBL `InvoiceLine`) + Positions-ID; `sourcePage` = `null` (reine XML) bzw. optional per Textsuche im PDF-Sichtteil |
| **ZUGFeRD MINIMUM / BASIC WL** | Kopfdaten und Summen aus XML, **Positionen über den Text-PDF-Pfad**; XML-Summen dienen als harte Gegenprüfung | Mustang + PDFBox | wie Text-PDF |
| **PDF mit brauchbarer Textschicht** | PDFBox-Text **mit Zeilen-IDs und Koordinaten** → LLM bekommt nummerierte Zeilen und referenziert sie → Backend löst Seite, Originaltext und Bounding-Box deterministisch auf | Apache PDFBox 3.0.x | exakt: Seite + Zeilentext + BBox aus `TextPosition` |
| **Scan-PDF (keine/kaputte Textschicht)** | Seite mit PDFBox auf ~300 dpi rendern → **Vision-LLM** extrahiert; **Tesseract (Tess4J)** liefert parallel Wort-Boxen für Herkunftsprüfung und Hervorhebung | PDFBox (`PDFRenderer`), Tess4J 5.21 + `tesseract-ocr-deu` | LLM liefert `sourcePage` + wörtlichen `sourceText`; Backend gleicht gegen OCR-Wörter ab → BBox; kein Treffer = Prüfhinweis |
| **Foto (JPG/PNG)** | EXIF-Rotation normalisieren, ggf. verkleinern → wie Scan (Vision-LLM + Tesseract-Abgleich) | ImageIO/Thumbnailator o. ä., Tess4J | wie Scan, `sourcePage = 1` |

**Tabula-java wird nicht empfohlen** (letzter Release 1.0.5 vom 2021-08-17, basiert auf PDFBox 2.0.x; Konflikt mit PDFBox 3). Tabellenerkennung übernimmt das LLM auf Basis der zeilen- und spaltentreuen PDFBox-Ausgabe.

**Dokument-KI-Dienste** (Azure Document Intelligence, Google Document AI, AWS Textract) werden für Phase 1 **nicht** empfohlen: zweiter Cloud-Anbieter, zusätzlicher Vertrag/Datenschutz, und bei 30 Rechnungen/Monat ist der Mehrwert gegenüber Vision-LLM + Tesseract-Abgleich gering. Sie bleiben eine Option hinter derselben Schnittstelle, falls der Korpus-Test für Fotos schlecht ausfällt. *(Nicht gegen Primärquellen geprüft, da die Seiten aus der Sandbox nicht erreichbar waren.)*

## 1. Entscheidungsregel: XML vs. Text vs. OCR/Vision

Reihenfolge der Prüfung je hochgeladener Datei (deterministisch im Backend, nicht im LLM):

1. **Reine XML-Datei** (`.xml`): Wurzelelement bestimmen.
   - `CrossIndustryInvoice` → CII (ZUGFeRD 2.x / Factur-X / XRechnung-CII)
   - `Invoice` / `CreditNote` → UBL (XRechnung-UBL)
   - Mustang macht genau diese Unterscheidung in `ZUGFeRDInvoiceImporter.getStandard()` ([Quelle](https://github.com/ZUGFeRD/mustangproject/blob/master/library/src/main/java/org/mustangproject/ZUGFeRD/ZUGFeRDInvoiceImporter.java)). → **XML-Pfad**.
2. **PDF mit eingebetteter Rechnungs-XML**: Mustang liest die PDF-Anhänge und erkennt die Dateinamen `factur-x.xml`, `zugferd-invoice.xml`, `ZUGFeRD-invoice.xml`, `xrechnung.xml` (sowie `order-x.xml`, `cida.xml`) ([`extractFiles`](https://github.com/ZUGFeRD/mustangproject/blob/master/library/src/main/java/org/mustangproject/ZUGFeRD/ZUGFeRDInvoiceImporter.java)). Dann Profil aus `ExchangedDocumentContext/GuidelineSpecifiedDocumentContextParameter/ID` lesen:

   | Guideline-ID (aus Mustang `Profiles.java`) | Profil | Positionen im XML? | Pfad |
   |---|---|---|---|
   | `urn:factur-x.eu:1p0:minimum` | MINIMUM | nein | Kopf aus XML, Positionen über Text/Vision |
   | `urn:factur-x.eu:1p0:basicwl` | BASIC WL | nein | Kopf aus XML, Positionen über Text/Vision |
   | `urn:cen.eu:en16931:2017#compliant#urn:factur-x.eu:1p0:basic` | BASIC | ja | XML-Pfad |
   | `urn:cen.eu:en16931:2017` | EN16931 (COMFORT) | ja | XML-Pfad |
   | `urn:cen.eu:en16931:2017#conformant#urn:factur-x.eu:1p0:extended` | EXTENDED | ja | XML-Pfad |
   | `urn:cen.eu:en16931:2017#compliant#urn:xeinkauf.de:kosit:xrechnung_3.0` | XRECHNUNG | ja | XML-Pfad |

   Quelle Guideline-IDs: [Mustang `Profiles.java`](https://github.com/ZUGFeRD/mustangproject/blob/master/library/src/main/java/org/mustangproject/ZUGFeRD/Profiles.java). Dass MINIMUM und BASIC WL keine Rechnungspositionen tragen, ist Teil der Profildefinition von ZUGFeRD/Factur-X ([FeRD-Downloads ZUGFeRD 2.4/2.5.2](https://www.ferd-net.de/en/downloads/publications/details/zugferd-252-english)); steuerlich gelten beide laut BMF-Schreiben vom 15.10.2024 **nicht** als E-Rechnung ([BMF-Schreiben, IHK-Abdruck](https://www.ihk.de/blueprint/servlet/resource/blob/6287096/b75ea97a08683f14991b4315c44fee1c/bmf-schreiben-15-10-2024-e-rechnung-data.pdf)). Im Restaurant-Alltag ist bei Großhändlern dennoch mit beiden zu rechnen, deshalb der Hybrid-Pfad.
   - Bei hybriden Rechnungen ist steuerlich der strukturierte XML-Teil maßgeblich (BMF-Schreiben a. a. O.). Für uns: **Bei Abweichung zwischen XML und Sichtteil gewinnt XML**, die Abweichung wird als Validierungshinweis gespeichert.
3. **PDF ohne Rechnungs-XML**: pro Seite die Textschicht mit PDFBox extrahieren und einen **Qualitätstest** machen:
   - genug Zeichen (z. B. ≥ 50 nicht-leere Zeichen pro Seite),
   - Anteil unbrauchbarer Zeichen klein (`U+FFFD`, Steuerzeichen, Private-Use-Bereich < ~5 %; typisch bei Schriften ohne `ToUnicode`-Tabelle),
   - Plausibilität: Ziffern und Dezimalkomma-Beträge vorhanden.
   - Seite besteht → **Text-Pfad**. Seite fällt durch → diese Seite über den **Bild-Pfad** (Mischdokumente sind möglich, die Entscheidung gilt pro Seite). Die Schwellwerte werden am synthetischen Korpus kalibriert.
4. **Bild (JPG/PNG)** → **Bild-Pfad**.
5. **Eskalation**: Wenn der Text-Pfad die Validierung (Summenprüfung) nicht besteht, wird dieselbe Seite zusätzlich als Bild an das Vision-LLM gegeben (Text + Bild in einem Aufruf). Ergebnis bleibt prüfpflichtig.

Begründung für „Vision vor klassischem OCR“ im Bild-Pfad: Bei 30+ Rechnungen/Monat zählt Genauigkeit, nicht Kosten; reine Tesseract-Ausgabe verliert bei Fotos und Tabellen leicht Spaltenbezüge, die das LLM dann raten müsste. Tesseract bleibt im Stack, aber als **Herkunfts- und Plausibilitätsquelle** (Wort-Boxen, Konfidenzen), nicht als alleinige Textquelle.

## 2. Pipelines im Detail

### 2.1 XML-Pfad (ZUGFeRD / Factur-X / XRechnung)

- **Bibliothek:** Mustangproject, Apache-2.0. Aktuell `core-2.26.0` vom 2026-08-25 ([Releases](https://github.com/ZUGFeRD/mustangproject/releases)); unterstützt ZUGFeRD 2.5.2 / Factur-X 1.09.2 seit 2.25.0, XRechnung-3.0.2-Validierung seit 2.19.0. Für das Einlesen genügt das Artefakt `org.mustangproject:library`; `validator` (README-Beispiel) zieht VeraPDF/Schematron mit und ist nur nötig, wenn wir formal validieren wollen. Kompiliert auf `maven.compiler.release` 11 ([pom](https://github.com/ZUGFeRD/mustangproject/blob/master/library/pom.xml)), läuft also auf jedem aktuellen JDK.
- **API** ([Quellcode](https://github.com/ZUGFeRD/mustangproject/blob/master/library/src/main/java/org/mustangproject/ZUGFeRD/ZUGFeRDInvoiceImporter.java)):
  ```java
  var importer = new ZUGFeRDInvoiceImporter();
  importer.doIgnoreCalculationErrors();      // sonst ArithmeticException bei Summenabweichung
  importer.setInputStream(pdfOrXmlStream);   // PDF; für reine XML: setRawXML(bytes) bzw. XRechnungImporter
  if (importer.canParse()) {
      Invoice invoice = importer.extractInvoice();
      String rawXml = importer.getUTF8();    // für Rohdaten-Ablage
  }
  ```
  `doIgnoreCalculationErrors()` ist wichtig: Wir wollen Rechenfehler des Lieferanten **sehen und protokollieren** (Konzept 4.7), nicht beim Import scheitern.
- **Rohdaten:** Original-XML unverändert speichern (`getUTF8()`), das gemappte Ergebnis getrennt.
- **Herkunft:** `sourceText` = serialisierter XML-Knoten der Position (bzw. kompakt: Positions-ID BT-126 + Bezeichnung + Menge + Preis), dazu ein XPath. `sourcePage` bleibt `null`; die UI zeigt für XML-Positionen den XML-Ausschnitt statt einer PDF-Markierung. Optional kann man die Positionsbezeichnung im PDF-Sichtteil per PDFBox-Textsuche finden und markieren (Bonus, nicht nötig).
- **Mapping-Aufwand:** Mustangs `Invoice`/`Item`-Modell ist auf Erzeugung ausgelegt; wir mappen es in unser eigenes Domänenmodell (Einheiten-Codes nach UN/ECE Rec 20, z. B. `KGM`, `H87`, `C62`, müssen in unsere Einheiten übersetzt werden). Gebindeinhalt (`packageContent`) steht meist **nicht** strukturiert im XML, sondern im Artikeltext → Zutaten-/Gebinde-Normalisierung braucht auch bei XML weiterhin das LLM bzw. Regeln.
- **Grenzen:** UBL-Import ist vorhanden (`getStandard()` erkennt `Invoice`/`CreditNote`, `extractInto` enthält UBL-XPaths), wurde in den Release-Notes aber immer wieder nachgebessert (2.22.0, 2.25.0) → **UBL-XRechnungen in den Testkorpus aufnehmen**. Mustang bringt eine eigene PDFBox-Version mit (2.20.0: PDFBox 3.0.6) → Versionen per Maven-`dependencyManagement` auf eine PDFBox-3.0.x angleichen.

### 2.2 Text-PDF-Pfad

- **Bibliothek:** Apache PDFBox **3.0.8** (Tag vom 2026-07-08, [GitHub-Tags](https://github.com/apache/pdfbox/tags)); `trunk` steht auf `4.0.0-SNAPSHOT`, 4.0 ist noch nicht veröffentlicht. Laden in 3.x über `Loader.loadPDF(...)` (das 2.x-`PDDocument.load` gibt es nicht mehr).
- **Text mit Koordinaten:** `PDFTextStripper` ableiten und `writeString(String text, List<TextPosition> textPositions)` überschreiben ([Quellcode 3.0.8](https://github.com/apache/pdfbox/blob/3.0.8/pdfbox/src/main/java/org/apache/pdfbox/text/PDFTextStripper.java)). `setSortByPosition(true)` liefert die Lesereihenfolge nach Koordinaten (wichtig für Tabellen), `getCurrentPageNo()` die Seite. `TextPosition` liefert `getXDirAdj()`, `getYDirAdj()`, `getWidthDirAdj()`, `getHeightDir()`, `getUnicode()`, `getRotation()`, `getPageHeight()` ([Quellcode](https://github.com/apache/pdfbox/blob/3.0.8/pdfbox/src/main/java/org/apache/pdfbox/text/TextPosition.java)).
- **Empfohlenes Vorgehen für Herkunft (der Kern dieser Recherche):**
  1. Backend baut pro Seite eine Liste `TextLine(id, page, text, bbox)`; `bbox` = Vereinigung der `TextPosition`-Rechtecke einer Zeile (`*DirAdj`-Werte sind rotationsbereinigt, Ursprung oben links).
  2. Das LLM bekommt den Text **mit Zeilen-IDs**, z. B. `[p2:L017] ZWIEBEL GELB 10KG   1 GEB   29,00   29,00`.
  3. Das JSON-Schema verlangt pro Position `sourceLineIds: ["p2:L017", "p2:L018"]` statt freiem `sourceText`.
  4. Backend löst die IDs auf: `sourcePage` = Seite, `sourceText` = **wörtlicher** Zeilentext aus PDFBox (nicht vom LLM abgeschrieben), Koordinaten = Vereinigung der BBoxen.
  5. Deterministische Kontrolle: Die extrahierten Zahlen (Menge, Preise) müssen im referenzierten Zeilentext vorkommen; sonst Prüfhinweis.
  Damit ist `sourceText` nie halluziniert, und die Hervorhebung im PDF-Viewer bekommt echte Koordinaten.
- **Grenzen:** Schriften ohne `ToUnicode` erzeugen unbrauchbaren Text (→ Qualitätstest, Bild-Pfad); mehrspaltige Layouts und mehrzeilige Artikelbezeichnungen (daher mehrere `sourceLineIds` erlauben); gedrehte Seiten (`DirAdj` hilft, trotzdem im Korpus testen); Text als Vektorpfade (kein Text extrahierbar → Bild-Pfad).

### 2.3 Bild-Pfad (Scan-PDF und Foto)

- **Vorbereitung:** Scan-PDF-Seiten mit `PDFRenderer.renderImageWithDPI(page, 300)` rendern. Fotos: EXIF-Orientierung anwenden (Java `ImageIO` ignoriert sie), auf eine sinnvolle Kantenlänge verkleinern; HEIC (iPhone) kann `ImageIO` nicht lesen – Konzept sieht nur PDF/PNG/JPG vor, HEIC also beim Upload ablehnen oder später ergänzen.
- **Extraktion:** Vision-fähiges LLM hinter der austauschbaren Schnittstelle. Beispiel Claude: PDF als `document`-Block (Text **und** Seitenbilder werden ausgewertet; Limits 32 MB pro Request, 600 Seiten) oder Seiten als `image`-Blöcke; offizielles Java-SDK `com.anthropic`. Wichtig: Die API-Funktion **Citations** liefert für PDFs zwar `page_location` (Seitennummern), ist aber **nicht mit Structured Outputs (`output_config.format`) kombinierbar** (400) – daher Herkunft über unser eigenes Schema statt über Citations. *(Quelle: Anthropic-API-Referenz, Stand 2026-11.)*
- **Herkunft:** Schema verlangt pro Position `sourcePage` und `sourceText` (wörtlich abgeschrieben). Parallel läuft **Tesseract** über dieselbe Seite und liefert Wörter mit Bounding-Box und Konfidenz (Tess4J: `getWords(List<BufferedImage>, pageIteratorLevel)`, `createDocumentsWithResults(...)` für hOCR/TSV, [Quellcode](https://github.com/nguyenq/tess4j/blob/master/src/main/java/net/sourceforge/tess4j/Tesseract.java)). Backend sucht `sourceText` per normalisiertem Fuzzy-Match (Groß/Klein, Leerraum, `0/O`, `1/l`) in den OCR-Zeilen der Seite → BBox. Kein Treffer oder Zahlen weichen ab → Position bekommt Prüfhinweis „Herkunft nicht bestätigt“.
- **Tesseract-Betrieb in Docker:**
  - Tess4J **5.21.0** (2026-11-07, Tesseract 5.5.4) ([Releases](https://github.com/nguyenq/tess4j/releases)); benötigt **Java 17+** (`maven.compiler.release` 17 im [pom](https://github.com/nguyenq/tess4j/blob/master/pom.xml)).
  - Tess4J bringt native Bibliotheken nur für `win32-x86-64` mit ([resources](https://github.com/nguyenq/tess4j/tree/master/src/main/resources)); unter Linux wird `libtesseract` per JNA aus dem System geladen → im Image `apt-get install tesseract-ocr tesseract-ocr-deu` (Debian liefert Tesseract 5.5.x) und `TESSDATA_PREFIX` setzen bzw. `setDatapath(...)`, `setLanguage("deu")`. Tesseract-Upstream: 5.5.4 vom 2026-10-28 ([Releases](https://github.com/tesseract-ocr/tesseract/releases)).
  - Alternativ Tesseract als eigener Sidecar-Container mit CLI-Aufruf; mit Tess4J im Backend-Image ist es aber ein Container weniger.
- **Grenzen:** Fotos von Thermobons (Wölbung, Ausbleichen, Unschärfe) bleiben die schwächste Klasse; handschriftliche Korrekturen auf Lieferscheinen erkennt Tesseract praktisch nicht, das Vision-LLM teilweise → immer prüfpflichtig. Vision-LLMs können Ziffern „glätten“ (z. B. plausiblen Preis statt gelesenen) → Summenprüfung und Tesseract-Abgleich sind die Gegenmittel.

## 3. Datenmodell-Konsequenzen (Vorschlag)

- `InvoiceItem.sourcePage` (Integer, nullable bei XML), `sourceText` (String, wörtlich aus PDFBox/XML bzw. vom LLM mit Bestätigungsstatus), zusätzlich:
  - `sourceRegion` (nullable): Seite + Rechteck in **PDF-Punkten, Ursprung oben links** (Bilder: Pixel + DPI, damit die UI skalieren kann).
  - `sourceKind`: `XML | PDF_TEXT | VISION`.
  - `sourceVerified` (boolean): Herkunft deterministisch bestätigt (immer bei XML/PDF_TEXT, bei VISION nur nach OCR-Treffer).
- Rohdaten je Dokument: Original, eingebettete XML, PDFBox-Zeilenliste (JSON), OCR-Ergebnis (TSV/hOCR) und LLM-Antwort getrennt ablegen (Konzept 4.5 „Rohdaten speichern“).

## 4. Versionen (Stand 2026-11-22)

| Komponente | Version | Datum | Quelle |
|---|---|---|---|
| Apache PDFBox | 3.0.8 (4.0 nur Snapshot) | 2026-07-08 | [Tags](https://github.com/apache/pdfbox/tags) |
| Mustangproject | 2.26.0 | 2026-08-25 | [Releases](https://github.com/ZUGFeRD/mustangproject/releases) |
| Tess4J | 5.21.0 | 2026-11-07 | [Releases](https://github.com/nguyenq/tess4j/releases) |
| Tesseract | 5.5.4 | 2026-10-28 | [Releases](https://github.com/tesseract-ocr/tesseract/releases) |
| tabula-java | 1.0.5 (veraltet) | 2021-08-17 | [Releases](https://github.com/tabulapdf/tabula-java/releases) |
| ZUGFeRD / Factur-X | 2.5.2 / 1.09.2 (in Mustang ab 2.25.0) | 2026-08 | [FeRD](https://www.ferd-net.de/en/downloads/publications/details/zugferd-252-english) |

## 5. Offene Punkte / nicht verifiziert

- Maven Central, pdfbox.apache.org, mustangproject.org, bundesfinanzministerium.de und die Anthropic-Doku-Seiten waren aus der Sandbox nicht erreichbar (Firewall 403). Versionen und APIs wurden deshalb über GitHub-Releases/-Quellcode belegt; BMF-Aussagen über den IHK-Abdruck des Schreibens und Sekundärzusammenfassungen. Vor der Umsetzung Maven-Koordinaten in Central gegenprüfen.
- Ein BMF-Ergänzungsschreiben vom 15.10.2025 existiert laut BMF-FAQ; ob es an Profilen/Vorrang XML etwas ändert, wurde nicht geprüft.
- Qualitätsschwellen (Textschicht-Test, Fuzzy-Match) und „Vision vs. Tesseract-Text als LLM-Eingabe“ müssen am synthetischen Korpus gemessen werden (gehört zur Teststrategie).
- Konkrete Vision-Fähigkeiten/Preise anderer LLM-Anbieter wurden nicht verglichen; die Pipeline setzt nur „Bild + strukturierte JSON-Ausgabe“ voraus.
