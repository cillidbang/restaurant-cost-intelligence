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

**Supplier** (Lieferant):
Ein Unternehmen, das dem Restaurant Waren liefert und dafür Rechnungen stellt.
_Avoid_: Deliverer, Vendor, Händler

**Grundrezept** (Base Recipe):
Ein Rezept, das selbst als Zutat in anderen Rezepten verwendet wird und eine definierte Ausbeute hat (z. B. 2 kg Ajvar-Grundsoße).
_Avoid_: Unterrezept, Halbfabrikat

**Ausbeute** (Yield):
Die Menge bzw. Portionenzahl, die ein Rezept ergibt; Bezugsgröße, um Rezeptkosten auf eine verwendete Teilmenge umzurechnen.
_Avoid_: Ertrag, Output
