# Rundung und Genauigkeit

Geldbeträge werden als `BigDecimal` geführt und als `numeric(19,4)` gespeichert, Mengen als `numeric(19,6)`, normalisierte Preise und Kalkulationspreise als `numeric(19,6)`. Zwischenergebnisse werden nicht gerundet: Rechnungen laufen mit `MathContext.DECIMAL64`, gerundet wird erst beim Speichern auf die Spalten-Skala und bei der Anzeige (Beträge 2, €/Basiseinheit 2–4 Nachkommastellen), jeweils mit `RoundingMode.HALF_UP` (kaufmännisch). Gedruckte Werte werden unverändert übernommen und nie nachgerundet. Die anteilige Verteilung eines Rechnungsrabatts wird auf 4 Nachkommastellen gerundet; eine Restdifferenz geht an die betragsgrößte Warenposition, damit die Summe exakt dem gedruckten Rabatt entspricht.

Verworfen: `HALF_EVEN` (Banker's Rounding) – weicht von der Rundung auf deutschen Rechnungen ab und würde Rechenbefunde erzeugen, die keine sind; `double` – nicht exakt.
