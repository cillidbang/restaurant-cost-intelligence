# Restaurant Cost Intelligence

Einkaufscontrolling für ein einzelnes Restaurant: aus Lieferantenrechnungen werden normalisierte Einkaufspreise, daraus Rezept- und Gerichtskosten.

## Language

### Belege

**Beleg** (PurchaseDocument):
Ein Dokument eines Suppliers über einen Einkauf; Oberbegriff für Rechnung, Gutschrift und Kassenbon.
_Avoid_: Dokument, Invoice (als Oberbegriff)

**Rechnung** (Invoice):
Beleg, mit dem ein Supplier gelieferte Ware und Leistungen in Rechnung stellt.
_Avoid_: Faktura

**Gutschrift** (Credit Note):
Beleg, der Beträge einer früheren Rechnung zurückerstattet; verweist immer auf diese Rechnung.
_Avoid_: Storno, Rechnungskorrektur

**Kassenbon** (Receipt):
Beleg eines Bareinkaufs, auf dem nur Bruttopreise stehen.
_Avoid_: Quittung, Bon

**Belegposition** (Line Item):
Eine Zeile eines Belegs, so wie gedruckt, mit genau einer Positionsart.
_Avoid_: Artikel, Zeile

**Positionsart**:
Die fachliche Rolle einer Belegposition: Ware, Pfand, Leergut, Rabatt, Gebühr oder Non-Food. Nur Ware wird einer Zutat zugeordnet.
_Avoid_: Kategorie, Typ

**Retoure**:
Gutschriftposition für zurückgegebene Ware; mindert die eingekaufte Menge, nicht den Preis.
_Avoid_: Rückgabe, Reklamation

**Preisnachlass**:
Gutschriftposition, die den Preis einer früheren Warenposition nachträglich senkt.
_Avoid_: Rabatt (für nachträgliche Minderungen)

**Rabatt**:
Auf dem Beleg selbst gewährte Minderung, entweder für eine Position (Zeilenrabatt) oder für den Warenwert eines Steuersatzes (Rechnungsrabatt).
_Avoid_: Bonus, Nachlass

**Effektiver Einkaufspreis**:
Preis einer Warenposition nach Verrechnung aller ihr zugeordneten Rabatte und Preisnachlässe; Grundlage der Preishistorie.
_Avoid_: Nettopreis (wenn der gedruckte gemeint ist)

**Revision**:
Eine freigegebene Fassung eines Belegs. Eine Korrektur nach Freigabe erzeugt eine neue Revision; frühere bleiben erhalten.
_Avoid_: Version, Änderung

**Freigabe**:
Bestätigung eines Belegs durch den Benutzer, ab der seine Warenpositionen in die Preishistorie eingehen.
_Avoid_: Genehmigung, Verbuchung

**Auto-Freigabe**:
Freigabe ohne Benutzerbestätigung; abschaltbar und nur für Rechnungen bekannter Supplier aus XML oder Text-PDF ohne Befunde mit vollständig per Alias zugeordneten Warenpositionen.
_Avoid_: automatische Verbuchung

### Verarbeitung und Prüfung

**Extraktionslauf** (ExtractionRun):
Ein unveränderlicher Verarbeitungsdurchgang eines Belegs mit Rohergebnis, Modell, Prompt- und Schema-Version; jeder erneute Lauf erzeugt einen neuen.
_Avoid_: Job, Versuch

**Prüfentwurf**:
Die bearbeitbaren Belegdaten vor der Freigabe, abgeleitet aus dem neuesten Extraktionslauf; erzeugt nie Preisdatensätze.
_Avoid_: Draft, Zwischenstand

**Prüfbefund** (Finding):
Vom Backend erzeugte Feststellung zu einem Beleg oder einer Belegposition mit Schwere blockierend, Warnung oder Info; blockierende Befunde sperren die Freigabe.
_Avoid_: Fehler, Konfidenz, Validierungsstatus

**Zuordnungsvorschlag**:
Vom LLM vorgeschlagene vorhandene oder neue Zutat für eine Warenposition ohne Alias-Treffer; wird erst durch Bestätigung zur Zuordnung.
_Avoid_: Match, Treffer (der gehört zum Alias)

**Änderungsprotokoll** (AuditLog):
Unveränderliche, fortlaufende Liste aller fachlichen Änderungen mit Zeitpunkt, Auslöser (Benutzer, System, LLM) und Vorher-/Nachher-Werten.
_Avoid_: Log, Historie, Verlauf (für das Protokoll selbst)

### Einkauf und Rezeptur

**Maßeinheit**:
Eine der Einheiten g, kg, ml, l oder Stück, in denen Mengen gemessen werden.
_Avoid_: Einheit (wenn eine Verpackung gemeint ist)

**Gebinde**:
Die Verpackungsform, in der ein Artikel abgerechnet wird (Kiste, Sack, Kasten, Karton, Bund …), beschrieben durch Anzahl × Inhalt × Maßeinheit.
_Avoid_: Packung, Verpackungseinheit, Einheit

**Grundmenge**:
Die tatsächlich eingekaufte Menge einer Warenposition in der Basiseinheit der Zutat (Menge × Gebindeanzahl × Gebindeinhalt, ggf. umgerechnet).
_Avoid_: Gesamtmenge, Basismenge

**Basiseinheit**:
Die eine Maßeinheit (kg, l oder Stück), in der eine Zutat geführt und bepreist wird.
_Avoid_: Standardeinheit, Referenzeinheit

**Umrechnungsregel**:
Zutatenspezifischer Faktor zwischen Gewicht, Volumen und Stück (Dichte oder Stückgewicht).
_Avoid_: Konvertierung, Faktor

**Normalisierter Preis**:
Effektiver Einkaufspreis einer Warenposition geteilt durch ihre Grundmenge, also Preis je Basiseinheit.
_Avoid_: Grundpreis, Einheitspreis

**Kalkulationspreis**:
Der Preis je Basiseinheit, mit dem Rezeptkosten gerechnet werden: gewichteter Durchschnitt der normalisierten Preise im Betrachtungszeitraum über alle Supplier.
_Avoid_: aktueller Preis, Durchschnittspreis

**Supplier** (Lieferant):
Ein Unternehmen, das dem Restaurant Waren liefert und dafür Rechnungen stellt; erkannt über USt-IdNr., IBAN oder Namen.
_Avoid_: Deliverer, Vendor, Händler

**Zutat** (NormalizedIngredient):
Eine einkaufbare Ware, wie sie in Rezepten verwendet wird. Zwei Artikel sind dieselbe Zutat, wenn ein Rezept sie ohne Änderung austauschen würde.
_Avoid_: Produkt, Artikel, Rohstoff

**Alias** (IngredientAlias):
Bestätigte Zuordnung einer Artikelbezeichnung eines Suppliers zu einer Zutat, samt Gebindedefinition.
_Avoid_: Mapping, Synonym

**Rezept** (Recipe):
Liste von Zutaten und Grundrezepten mit Mengen, die eine definierte Ausbeute ergibt.
_Avoid_: Rezeptur, Stückliste

**Rezeptversion**:
Unveränderliche Fassung eines Rezepts mit Gültigkeitsbeginn; jede Änderung erzeugt eine neue.
_Avoid_: Revision (die gehört zu Belegen)

**Grundrezept** (Base Recipe):
Ein Rezept, das selbst als Zutat in anderen Rezepten verwendet wird und eine definierte Ausbeute hat (z. B. 2 kg Ajvar-Grundsoße).
_Avoid_: Unterrezept, Halbfabrikat

**Ausbeute** (Yield):
Die Menge bzw. Portionenzahl, die ein Rezept ergibt; Bezugsgröße, um Rezeptkosten auf eine verwendete Teilmenge umzurechnen.
_Avoid_: Ertrag, Output

**Verwertbarkeit**:
Anteil einer eingekauften Zutat, der nach Putz-, Schäl-, Abtropf- oder Zapfverlust im Rezept ankommt.
_Avoid_: Ausbeute (die gehört zum Rezept), Schwund

**Gericht** (Dish):
Ein verkaufter Artikel – Speise oder Getränk – mit genau einem Rezept für eine Portion, Bruttoverkaufspreis und MwSt-Satz.
_Avoid_: Speise, Artikel, Produkt

**Wareneinsatzquote**:
Rezeptkosten einer Portion im Verhältnis zum Nettoverkaufspreis des Gerichts.
_Avoid_: Food Cost, Wareneinsatz (für die absolute Summe)

**Ziel-Wareneinsatzquote**:
Angestrebte Wareneinsatzquote, systemweit festgelegt und je Gericht überschreibbar.
_Avoid_: Soll-Quote

**Deckungsbeitrag I**:
Nettoverkaufspreis eines Gerichts minus Rezeptkosten einer Portion.
_Avoid_: Marge, Rohertrag

