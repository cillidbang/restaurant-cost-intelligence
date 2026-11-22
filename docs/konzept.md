# Restaurant Cost Intelligence
## Erweiterung des InvoiceTools um KI-gestützte Rechnungserfassung und Einkaufscontrolling

> Ausgangskonzept, Stand 2026-11-22. Getroffene Entscheidungen leben in der Wayfinder-Karte (GitHub-Issue mit Label `wayfinder:map`) und ihren Tickets; dort, wo sie von diesem Dokument abweichen, gilt die Karte.

## 1. Projektziel

Das bestehende InvoiceTool wird von einer reinen Rechnungsverwaltung zu einem System für Einkaufspreise, Wareneinsatz, Rezeptkosten, Margen und Frühwarnungen erweitert.

Das System soll eingehende Rechnungen nicht nur digital verwalten, sondern mithilfe eines Large Language Models (LLM) automatisch auslesen, interpretieren und wirtschaftlich relevante Informationen gewinnen.

Ziel ist eine zentrale Datenbasis, mit der Restaurants ihre Einkaufskosten überwachen, Rezepturen kalkulieren und wirtschaftliche Veränderungen frühzeitig erkennen können.

Das System soll insbesondere folgende Fragen beantworten:

- Was kostet ein Gericht aktuell, und wie hoch ist der Wareneinsatz?
- Welche Zutaten sind teurer geworden?
- Welche Gerichte verlieren dadurch an Marge?
- Was darf eine Zutat maximal kosten?
- Welcher Lieferant war zuletzt günstiger?
- Welche Rechnung enthält ungewöhnliche Preise?
- Welche Rechnungen wurden noch nicht vollständig verarbeitet?
- Welche Rechnungspositionen müssen manuell überprüft werden?

## 2. Grundarchitektur und Datenfluss

Rechnungen werden nicht direkt Gerichten zugeordnet.

Die zentrale Verbindung zwischen Einkauf und Rezeptur ist das `NormalizedIngredient`.

```text
Invoice
   |
   v
InvoiceItem
   |
   v
NormalizedIngredient
   |
   +------> PurchasePrice (Preishistorie)
   |
   v
RecipeIngredient
   |
   v
Recipe
   |
   v
Dish
   |
   +------> Kosten
   +------> Wareneinsatz
   +------> Marge
   +------> Alerts
```

Beispiel:

```text
Rechnungsposition:
ZWIEBEL GELB 10KG
Menge: 1 Gebinde
Gebindeinhalt: 10 kg
Nettopreis: 29,00 €

KI-Zuordnung:
NormalizedIngredient: Zwiebel

Normalisierung:
29,00 € / 10 kg = 2,90 €/kg
```

Die Rechnungsposition bleibt unverändert gespeichert. Die normalisierte Zutat dient als zentrale Referenz für Preisvergleiche und Rezeptkalkulationen.

## 3. Leitprinzipien

- Rohdaten behalten, Preise historisieren und niemals einfach überschreiben.
- KI ausschließlich zur Interpretation und Extraktion verwenden.
- Sämtliche wirtschaftlichen Berechnungen deterministisch im Backend durchführen.
- Unsichere KI-Zuordnungen sichtbar machen (Human-in-the-Loop).
- Jede gespeicherte Information muss auf ihre Herkunft zurückführbar sein.
- Rechnungen erst nach erfolgreicher Validierung und gegebenenfalls Benutzerfreigabe als verarbeitet markieren.
- Originaldokumente und extrahierte Daten getrennt speichern.
- Änderungen an bereits verarbeiteten Daten nachvollziehbar protokollieren.

# 4. Neues Modul: KI-gestützte Rechnungserfassung

## 4.1 Zielsetzung

Das Rechnungstool soll Rechnungen automatisiert einlesen und die darin enthaltenen Informationen strukturiert speichern.

Der Benutzer soll eine Rechnung hochladen können, ohne Lieferanten, Rechnungsnummern, Positionen oder Preise manuell eintragen zu müssen.

Die KI übernimmt die Erkennung und Zuordnung der Informationen. Das Backend validiert die Ergebnisse und speichert sie in der Datenbank.

## 4.2 Unterstützte Dokumentformate

- PDF
- PNG
- JPG / JPEG

Perspektivisch:
- Mehrseitige Rechnungen
- Eingescannte Dokumente
- Fotografierte Kassen- und Einkaufsbelege
- Elektronische Rechnungen im XML-Format, insbesondere XRechnung und ZUGFeRD

Bei strukturierten elektronischen Rechnungen sollen die vorhandenen Rechnungsdaten bevorzugt direkt aus dem XML extrahiert werden. OCR und LLM werden dort eingesetzt, wo sie tatsächlich benötigt werden.

## 4.3 Verarbeitungsprozess

```text
1. Rechnung hochladen
2. Originaldatei speichern
3. Dateiprüfung und Dublettenprüfung
4. Dokumentenanalyse
   - PDF-Text vorhanden? Ja --> Text extrahieren / Nein --> OCR / Vision
5. LLM-Extraktion
6. Strukturierte Rechnungsdaten
7. Backend-Validierung
   - Fehler / Unsicherheiten? Ja --> Manuelle Prüfung / Nein --> Freigabeprozess
8. Rechnung und Positionen speichern
9. Zutaten zuordnen
10. Preise normalisieren
11. PurchasePrice erstellen
12. Alerts und Preisanalysen aktualisieren
```

## 4.4 Schritt 1 – Rechnung hochladen

Der Benutzer lädt eine Rechnung über die Benutzeroberfläche hoch.

Das System prüft:
- Dateiformat
- Dateigröße
- Lesbarkeit
- Seitenanzahl
- Dateiintegrität

Anschließend wird die Originaldatei unverändert in einem Dateispeicher abgelegt.

Für jede Datei wird ein SHA-256-Hash berechnet. Dieser dient zur Erkennung identischer Dokumente.

Eine Rechnung darf nicht mehrfach versehentlich verarbeitet und in der Preishistorie berücksichtigt werden.

## 4.5 Schritt 2 – Dokumentenextraktion

Das System entscheidet anhand des Dokumenttyps über die geeignete Extraktionsmethode.

**PDF mit Textschicht:**
- Text direkt aus dem PDF extrahieren.
- Seitenstruktur soweit möglich erhalten.
- Tabellen und Rechnungspositionen erkennen.

**Gescannte PDFs und Bilder:**
- OCR beziehungsweise Vision einsetzen.
- Text, Tabellen und Zahlenwerte erkennen.
- Seiten- und Positionsinformationen erhalten.

Die extrahierten Rohdaten werden für spätere Nachvollziehbarkeit gespeichert.

## 4.6 Schritt 3 – LLM-Analyse

Das LLM erhält den extrahierten Rechnungstext beziehungsweise die erforderlichen Dokumentinhalte.

Es soll:
- Lieferanteninformationen erkennen.
- Rechnungsnummer und Rechnungsdatum erkennen.
- Rechnungspositionen identifizieren.
- Produktbezeichnungen übernehmen.
- Mengen und Einheiten erkennen.
- Einzelpreise und Gesamtpreise extrahieren.
- Umsatzsteuerinformationen erkennen.
- Zahlungsbedingungen erkennen.
- Produkt- und Zutatenbezeichnungen normalisieren beziehungsweise Zuordnungsvorschläge liefern.

Das LLM darf keine fehlenden Werte erfinden.

Nicht eindeutig erkennbare Informationen müssen als `null` zurückgegeben werden.

### Erwartetes Ausgabeformat

Die Ausgabe des LLM erfolgt in einem fest definierten JSON-Schema.

Beispiel:

```json
{
  "invoice": {
    "invoiceNumber": "RE-2026-001",
    "invoiceDate": "2026-11-15",
    "supplier": {
      "name": "Muster Lebensmittel GmbH",
      "vatId": "DE123456789"
    },
    "currency": "EUR",
    "totalNet": 29.00,
    "totalTax": 2.03,
    "totalGross": 31.03
  },
  "items": [
    {
      "rawDescription": "ZWIEBEL GELB 10KG",
      "quantity": 1,
      "rawUnit": "Gebinde",
      "packageContent": 10,
      "packageUnit": "kg",
      "netUnitPrice": 29.00,
      "netTotalPrice": 29.00,
      "taxRate": 7,
      "normalizedIngredientSuggestion": "Zwiebel",
      "confidenceScore": 0.97
    }
  ]
}
```

Das Schema wird serverseitig definiert und validiert. Das LLM darf keine zusätzlichen, nicht vorgesehenen Datenstrukturen eigenständig festlegen.

## 4.7 Schritt 4 – Validierung

Nach der KI-Extraktion prüft das Backend die Daten.

**Formale Prüfungen:**
- Rechnungsnummer vorhanden?
- Rechnungsdatum gültig?
- Lieferant identifizierbar?
- Mengen und Preise numerisch?
- Währung vorhanden?
- Rechnungspositionen vorhanden?

**Mathematische Prüfungen:**
- Stimmen Menge und Einzelpreis mit dem Positionsgesamtpreis überein?
- Stimmen Nettobetrag und Steuerbetrag mit dem Bruttobetrag überein?
- Sind Rundungsabweichungen innerhalb definierter Grenzen?
- Sind die Summen der Positionen mit den Rechnungssummen vereinbar?

**Plausibilitätsprüfungen:**
- Sind negative Mengen oder Preise vorhanden?
- Ist ein ungewöhnlich hoher Einzelpreis vorhanden?
- Ist die Verpackungsgröße plausibel?
- Ist die Rechnungsnummer bereits bekannt?
- Existiert eine identische Rechnung?

Abweichungen werden gespeichert und entsprechend gekennzeichnet. Eine rechnerische Abweichung darf nicht automatisch durch das System korrigiert werden, ohne die ursprünglichen Werte zu erhalten.

## 4.8 Schritt 5 – Manuelle Prüfung und Freigabe

Der Benutzer erhält eine Rechnungsansicht mit zwei Bereichen:

**Linke Seite:** Originalrechnung als PDF oder Bild.

**Rechte Seite:** Erkannte Rechnungsinformationen, Lieferant, Rechnungsnummer, Rechnungsdatum, Rechnungspositionen, Mengen und Preise, vorgeschlagene Zutatenzuordnungen, Validierungsergebnisse.

Der Benutzer kann:
- Erkannte Werte korrigieren.
- Zutaten zuordnen.
- Lieferanten auswählen.
- Positionen ausschließen.
- Die gesamte Rechnung freigeben.
- Die Verarbeitung erneut starten.

Erst nach erfolgreicher Freigabe werden die Positionen für die reguläre Preisberechnung berücksichtigt.

## 4.9 Verarbeitungsstatus

| Status | Bedeutung |
|---|---|
| `UPLOADED` | Datei hochgeladen |
| `PROCESSING` | Dokument wird verarbeitet |
| `EXTRACTED` | Daten extrahiert |
| `VALIDATION_REQUIRED` | Manuelle Prüfung notwendig |
| `READY_FOR_APPROVAL` | Prüfung erfolgreich |
| `APPROVED` | Rechnung freigegeben |
| `REJECTED` | Rechnung abgelehnt |
| `FAILED` | Verarbeitung fehlgeschlagen |

Die Verarbeitung muss wiederholbar sein. Ein erneuter KI-Aufruf darf keine zusätzlichen Rechnungen oder Preisdatensätze erzeugen.

# 5. Datenmodell

| Entity | Wichtige Felder |
|---|---|
| `Invoice` | supplier, invoiceDate, invoiceNumber, totalNet, totalGross, status |
| `InvoiceDocument` | invoice, fileName, storageKey, mimeType, fileHash, uploadedAt |
| `InvoiceExtraction` | invoice, model, promptVersion, rawOutput, extractionStatus, createdAt |
| `InvoiceItem` | invoice, rawDescription, quantity, rawUnit, netUnitPrice, netTotalPrice, confidenceScore |
| `NormalizedIngredient` | name, baseUnit, targetPrice, maximumPrice, criticalPrice |
| `IngredientAlias` | supplier, rawDescription, normalizedIngredient |
| `PurchasePrice` | ingredient, supplier, invoiceItem, date, quantity, unit, normalizedPrice |
| `Recipe` | name, description, version |
| `RecipeIngredient` | recipe, ingredient, quantity, unit |
| `Dish` | name, grossSellingPrice, vatRate, recipe |
| `Alert` | type, severity, title, description, ingredient/dish, resolved |

**InvoiceDocument:** Das Originaldokument wird unabhängig von den extrahierten Daten gespeichert und kann jederzeit erneut analysiert werden.

**InvoiceExtraction:** Jeder Extraktionslauf wird nachvollziehbar gespeichert (erneute Verarbeitung mit anderem Modell, Vergleich, Fehleranalyse, Modell- und Promptversionen).

**InvoiceItem:** Zusätzlich `packageContent`, `packageUnit`, `taxRate`, `sourcePage`, `sourceText`, `normalizedIngredient`, `mappingStatus`. Originalbezeichnung und Originaleinheiten dürfen nicht verloren gehen.

**PurchasePrice:** Jeder Preisdatensatz ist auf eine freigegebene Rechnungsposition zurückführbar. Die Preishistorie wird ausschließlich ergänzt, nie überschrieben.

# 6. Zutaten- und Preisnormalisierung

| Rechnungsbezeichnung | Normalisierte Zutat |
|---|---|
| ZWIEBEL GELB 10KG | Zwiebel |
| SPEISEZWIEBEL 5 KG | Zwiebel |
| ZWIEBELN GELB | Zwiebel |
| TOMATEN ROMA 6KG | Tomate |

## 6.1 Alias-System

Bestätigte Zuordnungen werden in `IngredientAlias` gespeichert. Eine bekannte Kombination aus Lieferant und Rechnungsbezeichnung wird direkt wiederverwendet. Unbekannte Bezeichnungen werden durch das LLM analysiert und einer bestehenden Zutat vorgeschlagen oder als neue Zutat zur Prüfung angeboten.

## 6.2 Einheiten und Gebinde

| Einkauf | Normalisierung |
|---|---|
| 10 kg für 29 € | 2,90 €/kg |
| 5 kg für 17,50 € | 3,50 €/kg |
| 12 Liter für 24 € | 2,00 €/Liter |
| 100 Stück für 15 € | 0,15 €/Stück |

Unterstützte Einheiten: g, kg, ml, l, Stück (pcs). Eine Umrechnung zwischen Gewicht, Volumen und Stück erfolgt nur mit expliziter Umrechnungsregel (z. B. produktspezifische Dichte). Gebindegrößen, Packungsanzahl und Grundmengen werden getrennt gespeichert.

# 7. Preismanagement

## 7.1 Preisstrategien

- Latest Price
- Durchschnitt der letzten X Tage
- Weighted Average (Standard)

```text
10 kg à 8 €/kg
30 kg à 10 €/kg
(80 € + 300 €) / 40 kg = 9,50 €/kg
```

Nur vergleichbare, freigegebene Einkäufe zählen. Gutschriften, Retouren, Rabatte und nachträgliche Rechnungskorrekturen müssen berücksichtigt werden. Die Preishistorie enthält normalisierten Preis, Einkaufsdatum, Lieferant, Menge und Referenz zur Rechnungsposition.

## 7.2 Preisgrenzen

`targetPrice`, `maximumPrice`, `criticalPrice` je normalisierter Zutat als Grundlage für spätere Warnmeldungen.

# 8. Rezept- und Gerichtskalkulation

## 8.1 Rezeptverwaltung

```text
Rezept: Tomatensuppe
500 g Tomaten
100 g Zwiebeln
20 ml Olivenöl
10 g Salz
```

Jede Zutat wird mit einem `NormalizedIngredient` verknüpft.

## 8.2 Rezeptkosten

Kosten einer Zutat = benötigte Menge × normalisierter Einkaufspreis; Rezeptkosten = Summe. Später: Rezeptausbeute, Gar- und Putzverluste.

## 8.3 Wareneinsatz und Marge

- Wareneinsatzquote = Rezeptkosten / Nettoverkaufspreis × 100
- Deckungsbeitrag I = Nettoverkaufspreis − Rezeptkosten

Der Bruttoverkaufspreis wird zuvor um die zutreffende Umsatzsteuer bereinigt. Personal, Miete und Gemeinkosten sind nicht enthalten.

# 9. AI Pipeline und Confidence

```text
PDF/Bild -> OCR/Vision -> Strukturierte Rechnungspositionen -> Alias bekannt?
  Ja  -> Bestehende Zuordnung verwenden
  Nein -> LLM schlägt Zutat vor -> Confidence Score -> Prüfung / Freigabe -> Alias speichern
```

| Confidence | Aktion |
|---|---|
| ≥ 0,95 | Automatische Übernahme möglich |
| 0,75–0,95 | Prüfung empfohlen |
| < 0,75 | Manuelle Zuordnung erforderlich |

Grenzwerte konfigurierbar. Der Confidence Score ist keine alleinige Qualitätsgarantie. Bei Rechnungsnummern, Gesamtbeträgen und Steuerwerten sind unabhängig davon Plausibilitätsprüfungen erforderlich.

# 10. Alerts und Frühwarnsystem

| Alert | Beschreibung |
|---|---|
| `PRICE_INCREASE` | Einkaufspreis ist gestiegen |
| `PRICE_DECREASE` | Einkaufspreis ist gesunken |
| `PRICE_OUTLIER` | Ungewöhnlicher Einkaufspreis |
| `MAXIMUM_PRICE_EXCEEDED` | Maximalpreis überschritten |
| `CRITICAL_PRICE_EXCEEDED` | Kritischer Preis überschritten |
| `DISH_MARGIN_DECREASE` | Marge eines Gerichts gesunken |
| `CHEAPER_SUPPLIER_FOUND` | Günstigerer Lieferant gefunden |
| `INVOICE_VALIDATION_ERROR` | Fehler bei der Rechnungsprüfung |

Alerts enthalten eine nachvollziehbare Begründung (alter/neuer Preis, Veränderung in %, betroffene Gerichte).

# 11. Technische Architektur

Module: Invoice Management, Document Processing, AI Service, Validation Service, Ingredient Management, Purchase Management, Recipe Management, Alert Service.

## 11.1 Verarbeitung im Hintergrund

KI-Verarbeitung asynchron; Upload gibt sofort Rückmeldung; ein Hintergrundprozess übernimmt OCR, LLM-Analyse und Validierung; fehlgeschlagene Schritte sind erneut startbar.

## 11.2 Fehlerbehandlung

PDF unlesbar, OCR erkennt Werte nicht, LLM liefert ungültiges JSON, Positionen fehlen, Lieferant nicht identifizierbar, Rechnungsnummer existiert bereits, Datenbank- oder KI-Service nicht erreichbar. Jeder Fehler erhält Status und Meldung; erneute Verarbeitung dupliziert nichts.

# 12. Sicherheit und Datenintegrität

Zugriffsschutz, sichere Ablage, verschlüsselte Übertragung, keine API-Schlüssel im Frontend, Protokollierung von Änderungen und Freigaben, Lösch- und Aufbewahrungskonzept, AVV-Prüfung beim LLM-Anbieter. Rechnungsinhalte sind nicht vertrauenswürdige Eingaben; Anweisungen in einer Rechnung dürfen keine System- oder Modellanweisungen verändern.

# 13. MVP-Stufen

1. **Structured Invoice Data**: Upload, Originale anzeigen, Rechnungen und Positionen speichern, Lieferanten und Zutaten manuell zuordnen, Preise normalisieren, Preishistorie.
2. **Recipe Costs**: Zutatenverwaltung, Gerichte und Rezepturen, Rezeptkosten, Wareneinsatzquote, Deckungsbeitrag.
3. **AI Invoice Processing**: OCR/Textextraktion, LLM-Erkennung, JSON-Ausgabe, Positionserkennung, Vorschläge, Confidence, Prüfung und Freigabe, Alias-System.
4. **Alerts**: Preissteigerungen, Ausreißer, Ziel-/Maximalpreise, Margenveränderungen, günstigere Lieferanten.
5. **Dashboard und Optimierung**: Einkaufsdashboard, Preisentwicklung, Lieferantenvergleich, Margenentwicklung, Benachrichtigungen, Handlungsempfehlungen.

Empfohlene Reihenfolge: InvoiceDocument → Invoice → InvoiceItem → NormalizedIngredient → Manuelle Zuordnung → Preisnormalisierung → PurchasePrice → Preishistorie → Recipe/RecipeIngredient → Recipe Costs → AI Invoice Processing → IngredientAlias → Alerts → Dashboard → Lieferantenvergleich.

# 14. Future Scope

- Getränke: `BOTTLE`, `DRAFT` (Fasspreis / verkaufbare Liter, Zapfverlust), `MIXED` (Cocktails als Rezepturen).
- Schwund und Verluste: Garverlust, Putzverlust, Zapfverlust, Ausschankverlust, verdorbene Ware, Bruch, Fehlproduktion.
- Weitere: Inventur, Lagerbestand, Bestellvorschläge, Preisempfehlungen, historische Margen, Forecasting, erweiterte Dashboards, Benachrichtigungen, Kassen- und Warenwirtschaftsintegration.

# 15. Erfolgskriterien

1. Rechnungen können zuverlässig hochgeladen und gespeichert werden.
2. Rechnungsdaten und Positionen werden strukturiert extrahiert.
3. Originaldokumente bleiben jederzeit abrufbar.
4. Fehlerhafte oder unsichere KI-Ergebnisse können manuell korrigiert werden.
5. Rechnungspositionen können eindeutig normalisierten Zutaten zugeordnet werden.
6. Einkaufspreise werden korrekt auf Basiseinheiten umgerechnet.
7. Die Preishistorie bleibt vollständig nachvollziehbar.
8. Rezeptkosten werden anhand der Einkaufspreise korrekt berechnet.
9. Preisveränderungen können erkannt und dargestellt werden.
10. Alle wirtschaftlichen Berechnungen sind unabhängig vom LLM reproduzierbar.
