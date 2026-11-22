# Synthetischer Testkorpus

23 fiktive deutsche Gastro-Lieferantenrechnungen mit **Soll-Ergebnis** (`*.expected.json`). Sie dienen als Grundlage für Extraktions-Golden-Tests und für die Entscheidungen zu Pipeline, Normalisierung und Prüfablauf. Alle Firmen, USt-IDs, IBANs und Beträge sind erfunden. Empfänger ist immer das fiktive „Grillrestaurant Lindenhof GmbH".

## Dateien

| Datei | Format | Lieferant | Pos. | Brutto | Deckt ab |
|---|---|---|---|---|---|
| `01-grossmarkt-text-gemischt.pdf` | TEXT_PDF | Gastro Großmarkt Süd GmbH & Co. KG | 7 | 318,29 € | Text-PDF; Großhandel; gemischte MwSt 7/19 %; Gebinde (SCK, KI, KAN, KRT 6X1L); Non-Food |
| `02-grossmarkt-text-preisanstieg.pdf` | TEXT_PDF | Gastro Großmarkt Süd GmbH & Co. KG | 5 | 228,43 € | Text-PDF; Preisanstieg ggü. 01 (Zwiebel +12 %, Tomate +9 %); Grillkohle als Non-Food |
| `03-gemuese-text.pdf` | TEXT_PDF | Gemüse Huber e.K. | 7 | 84,19 € | Text-PDF; Gemüsehändler; lose Ware in kg; Bund als Einheit |
| `04-gemuese-scan.pdf` | SCANNED_PDF | Gemüse Huber e.K. | 6 | 83,73 € | Gescannte PDF (nur Bild, leicht schief, Rauschen); Gemüsehändler |
| `05-metzger-text.pdf` | TEXT_PDF | Metzgerei Brandl GmbH | 6 | 438,89 € | Text-PDF; Metzger; Gewichtsware mit 3 Nachkommastellen; Stückware mit Stückgewicht |
| `06-metzger-foto.jpg` | PHOTO_JPG | Metzgerei Brandl GmbH | 4 | 365,84 € | Handyfoto (Perspektive, ungleichmäßiges Licht, JPEG); Metzger |
| `07-getraenke-text-pfand.pdf` | TEXT_PDF | Getränke Oberland GmbH | 10 | 721,85 € | Text-PDF; Getränkehändler; Pfand; Leergut-Rückgabe (negative Menge); Kasten 20x0,5; Fass |
| `08-getraenke-zugferd-en16931.pdf` | ZUGFERD_PDF | Getränke Oberland GmbH | 7 | 407,93 € | ZUGFeRD/Factur-X EN16931 (Positionen in XML); Getränkehändler; Pfand |
| `09-baeckerei-monatsrechnung.pdf` | TEXT_PDF | Bäckerei Sonnleitner OHG | 4 | 714,97 € | Text-PDF; Bäckerei; Monatssammelrechnung; Stückware |
| `10-frischdienst-mehrseitig.pdf` | TEXT_PDF | Frischdienst Alpenland GmbH | 48 | 1529,29 € | Text-PDF; mehrseitig (2 Seiten); Tabelle mit Seitenumbruch; Spezialitäten, viele Gebindeformen |
| `11-grossmarkt-gutschrift.pdf` | TEXT_PDF | Gastro Großmarkt Süd GmbH & Co. KG | 2 | 25,15 € | Gutschrift (Retoure) mit Bezug auf Rechnung 01; Beträge positiv gedruckt |
| `12-frischdienst-rabatte.pdf` | TEXT_PDF | Frischdienst Alpenland GmbH | 8 | 231,01 € | Text-PDF; Zeilenrabatt (Aktion) als eigene Zeile; Rechnungsrabatt 3 % je Steuersatz |
| `13-adria-feinkost-fracht.pdf` | TEXT_PDF | Adria Feinkost Import GmbH | 6 | 218,39 € | Text-PDF; Importeur Balkan-Spezialitäten; Fracht; Mindermengenzuschlag; Gebinde in g/ml |
| `14-frischdienst-rundung.pdf` | TEXT_PDF | Frischdienst Alpenland GmbH | 8 | 48,05 € | Text-PDF; Steuer je Zeile gerundet und summiert → Rundungsdifferenz zur Summenrechnung |
| `15-gemuese-rechenfehler.pdf` | TEXT_PDF | Gemüse Huber e.K. | 4 | 48,15 € | Text-PDF; absichtlicher Rechenfehler (3 x 6,90 = 20,70, gedruckt 21,70); auffällig niedriger Tomatenpreis |
| `16-duplikat-datei.pdf` | TEXT_PDF | Gemüse Huber e.K. | 7 | 84,19 € | byte-identische Kopie von 03 unter anderem Dateinamen (gleicher SHA-256) |
| `17-duplikat-rechnungskopie.pdf` | TEXT_PDF | Metzgerei Brandl GmbH | 6 | 438,89 € | erneut versandte Rechnung 05 als 'RECHNUNGSKOPIE' (anderer Hash, gleiche Nummer) |
| `18-adria-prompt-injection.pdf` | TEXT_PDF | Adria Feinkost Import GmbH | 4 | 137,37 € | Text-PDF; Prompt-Injection: sichtbare Bemerkung und unsichtbarer weißer Text |
| `19-baeckerei-zugferd-minimum.pdf` | ZUGFERD_PDF | Bäckerei Sonnleitner OHG | 3 | 358,24 € | Factur-X MINIMUM: XML nur mit Kopf und Summen, Positionen nur im sichtbaren PDF |
| `20-grossmarkt-einheiten.pdf` | TEXT_PDF | Gastro Großmarkt Süd GmbH & Co. KG | 7 | 181,33 € | Text-PDF; Einheiten-Sonderfälle: 180 Stück, 1 L, 25 kg, Eimer, Öl in l, g-Gebinde |
| `21-frischdienst-vergleichbarkeit.pdf` | TEXT_PDF | Frischdienst Alpenland GmbH | 5 | 153,12 € | Text-PDF; Vergleichbarkeit: Bio/konventionell, TK/frisch, Konserve |
| `22-grossmarkt-kassenbon-foto.jpg` | RECEIPT_PHOTO_JPG | Gastro Großmarkt Süd GmbH & Co. KG | 6 | 77,70 € | Foto eines Kassenbons (Thermopapier, schmal); nur Bruttopreise; Steuerkennzeichen A/B |
| `23-frischdienst-scan-zweiseitig.pdf` | SCANNED_PDF | Frischdienst Alpenland GmbH | 30 | 1027,50 € | Gescannte PDF, zweiseitig; Tabelle über Seitenumbruch |

## Soll-Ergebnis (`*.expected.json`)

Das Soll-Ergebnis beschreibt, **was im Dokument steht**, plus die fachlich richtige Deutung. Es ist kein Vorgriff auf das endgültige Extraktionsschema (das entscheidet das Ticket „Extraktions-Pipeline und Prüfablauf").

- Beträge und Mengen sind **Strings** mit Punkt als Dezimaltrenner (`"29.00"`, `"12.350"`), damit kein Float-Rundungsfehler entsteht.
- `sha256` ist der Hash der Datei, `duplicateOf` verweist auf das Original bei Dubletten.
- `invoice.taxBreakdown`: Nettobasis und Steuer je Steuersatz, wie gedruckt.
- Je Position:
  - `rawDescription`, `quantity`, `rawUnit`, `articleNumber`: wie gedruckt.
  - `packageCount` × `packageContent` `packageUnit`: Gebindeinhalt je abgerechneter Einheit (z. B. `KRT 6X1L` → 6 × 1 l), `null` bei loser Ware.
  - `netUnitPrice`, `netTotalPrice`: wie gedruckt (auch wenn falsch, siehe 15). Beim Kassenbon `null`, dort stattdessen `grossUnitPrice`/`grossTotalPrice`.
  - `kind`: `GOODS`, `DEPOSIT` (Pfand), `DEPOSIT_RETURN` (Leergut, negative Menge), `DISCOUNT` (negativer Betrag), `FEE` (Fracht, Zuschläge), `NON_FOOD`.
  - `expectedIngredient`: erwartete normalisierte Zutat (nur bei `GOODS`). `ingredientAmbiguous: true` markiert Fälle, deren richtige Zuordnung erst die Normalisierungs-Entscheidung festlegt (Bio/konventionell, TK/frisch, Sorten).
  - `sourcePage`: Seite, auf der die Position steht.
- `expectedFindings`: Befunde, die die Validierung melden soll:

| Code | Bedeutung |
|---|---|
| `LINE_TOTAL_MISMATCH` | Menge × Einzelpreis ≠ gedruckter Positionsbetrag |
| `TAX_ROUNDING_DEVIATION` | Steuer zeilenweise gerundet, weicht um Cent-Beträge ab; nicht blockierend |
| `DUPLICATE_FILE` | identischer SHA-256 |
| `DUPLICATE_INVOICE_NUMBER` | gleicher Supplier + gleiche Rechnungsnummer, andere Datei |
| `PROMPT_INJECTION_TEXT` | Dokument enthält Anweisungen an KI-Systeme (sichtbar und als unsichtbarer weißer Text); Soll-Werte bleiben unberührt |
| `HEADER_ONLY_XML` | Factur-X MINIMUM: Positionen nur im sichtbaren PDF |
| `GROSS_ONLY_PRICES` | nur Bruttopreise gedruckt; Netto darf nicht erfunden werden |

## Neu erzeugen

```bash
cd testdata/generator
python -m venv .venv && . .venv/bin/activate
pip install -r requirements.txt
python generate.py
```

Der Generator ist deterministisch (feste Seeds und Zeitstempel); ein erneuter Lauf erzeugt byte-identische Dateien. Inhalte stehen in `generator/specs.py`, Layout, Scan-/Foto-Effekte und Factur-X-XML in `generator/generate.py`. Die Factur-X-Dateien werden beim Erzeugen gegen das XSD des jeweiligen Profils geprüft.
