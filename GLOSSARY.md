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
Ein Unternehmen, das dem Restaurant Waren liefert und dafür Rechnungen stellt.
_Avoid_: Deliverer, Vendor, Händler

**Zutat** (NormalizedIngredient):
Eine einkaufbare Ware, wie sie in Rezepten verwendet wird. Zwei Artikel sind dieselbe Zutat, wenn ein Rezept sie ohne Änderung austauschen würde.
_Avoid_: Produkt, Artikel, Rohstoff

**Alias** (IngredientAlias):
Bestätigte Zuordnung einer Artikelbezeichnung eines Suppliers zu einer Zutat, samt Gebindedefinition.
_Avoid_: Mapping, Synonym

**Grundrezept** (Base Recipe):
Ein Rezept, das selbst als Zutat in anderen Rezepten verwendet wird und eine definierte Ausbeute hat (z. B. 2 kg Ajvar-Grundsoße).
_Avoid_: Unterrezept, Halbfabrikat

**Ausbeute** (Yield):
Die Menge bzw. Portionenzahl, die ein Rezept ergibt; Bezugsgröße, um Rezeptkosten auf eine verwendete Teilmenge umzurechnen.
_Avoid_: Ertrag, Output
