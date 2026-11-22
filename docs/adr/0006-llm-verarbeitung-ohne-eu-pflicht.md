# LLM-Verarbeitung über die Claude API ohne EU-Datenresidenz

Die Rechnungsextraktion läuft über die Claude API (Verarbeitung `global`), nicht über einen EU-gebundenen Weg. Die Belege sind B2B-Lieferantenrechnungen mit wenig personenbezogenen Daten (Namen von Einzelkaufleuten, IBAN, Ansprechpartner) und ohne besondere Kategorien; die Übermittlung in die USA stützt sich auf den in den Commercial Terms enthaltenen Auftragsverarbeitungsvertrag mit EU-Standardvertragsklauseln, ggf. zusätzlich auf das EU-US Data Privacy Framework. Voraussetzungen: geschäftlicher API-Account und ein Eintrag im Verzeichnis der Verarbeitungstätigkeiten (Empfänger Anthropic, Drittland USA, Garantie SCC).

Ausweichweg, falls EU-Verarbeitung nötig wird (EuGH kippt das Data Privacy Framework im Verfahren C-703/25 P oder ein Berater verlangt es): dasselbe Modell über Amazon Bedrock mit EU-Geo-Profil (`eu.anthropic.claude-opus-5-5`) per Spring-AI-Bedrock-Adapter hinter `LlmClient`, danach ein Golden-Test-Lauf; vorher die EU-Verfügbarkeit von Opus 5.5 auf Bedrock prüfen. Der Adapter wird erst dann gebaut. OpenAI mit EU-Datenresidenz ist verworfen, weil das Modell wechselt und die Freischaltung über den Vertrieb läuft.

Einschätzung ohne Rechtsberatung, Stand November 2026.
