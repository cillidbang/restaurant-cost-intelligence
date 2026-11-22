# Restaurant Cost Intelligence

Einkaufscontrolling für ein einzelnes Restaurant: aus Lieferantenrechnungen werden normalisierte Einkaufspreise, daraus Rezept- und Gerichtskosten.

## Language

**Supplier** (Lieferant):
Ein Unternehmen, das dem Restaurant Waren liefert und dafür Rechnungen stellt.
_Avoid_: Deliverer, Vendor, Händler

**Grundrezept** (Base Recipe):
Ein Rezept, das selbst als Zutat in anderen Rezepten verwendet wird und eine definierte Ausbeute hat (z. B. 2 kg Ajvar-Grundsoße).
_Avoid_: Unterrezept, Halbfabrikat

**Ausbeute** (Yield):
Die Menge bzw. Portionenzahl, die ein Rezept ergibt; Bezugsgröße, um Rezeptkosten auf eine verwendete Teilmenge umzurechnen.
_Avoid_: Ertrag, Output
