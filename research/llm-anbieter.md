# Recherche: LLM-Anbieter für die Rechnungsextraktion

> Ticket: [#4](https://github.com/cillidbang/restaurant-cost-intelligence/issues/4) · Stand: 2026-11-22 · Wegwerf-Branch `research/llm-anbieter`
>
> Grundlage sind Primärquellen: Anbieter-Dokumentation, Preisseiten, Vertragsbedingungen und die Quellcode-Repositories der SDKs und Frameworks. Seiten, die nicht direkt abrufbar waren (Google `ai.google.dev` / `docs.cloud.google.com` wurden von der Sandbox-Firewall blockiert), sind über Suchauszüge dieser Seiten belegt und als **(Auszug)** markiert. Diese Angaben vor einer endgültigen ADR noch einmal direkt prüfen.

## Empfehlung (Kurzfassung)

- **Standard:** **Anthropic Claude Opus 5.5** (`claude-opus-5-5`) über die Claude API, mit Structured Outputs (`output_config.format`), PDF als `document`-Block (base64), Anbindung über das offizielle Java-SDK `com.anthropic` oder Spring AI 2.1.
- **Ausweichoption:** **OpenAI GPT-6.2 Sol** (`gpt-6.2-sol`, bei Bedarf `gpt-6.2-astra`) über die Responses API mit Structured Outputs (`strict`).
- **Wenn EU-Verarbeitung Pflicht wird:** dasselbe Claude-Modell über **Amazon Bedrock mit EU-Geo-Profil** (`eu.anthropic.claude-opus-5-5`) oder OpenAI mit EU-Datenresidenz (`eu.api.openai.com`). Wegen der austauschbaren Schnittstelle ist das ein reiner Konfigurationswechsel.
- **Gemini** ist technisch brauchbar, aber dritte Wahl: Die Doku garantiert bei Structured Outputs nur syntaktisch gültiges JSON, Logprobs sind für 3.x abgekündigt, und die Modelle wechseln oft (viele Preview-IDs, Abschaltungen im Nov. 2026).
- **Confidence:** Kein Anbieter liefert für die aktuellen Spitzenmodelle verwertbare Token-Logprobs. Die Konfidenz muss **regelbasiert im Backend** entstehen (Rechenproben, Belegstellen-Abgleich, Format-Parsing), ergänzt um ein selbst gemeldetes Unsicherheits-Flag als schwaches Signal. Siehe [Confidence](#confidence).
- **Kosten** sind bei ~30–100 Rechnungen/Monat bei allen Kandidaten vernachlässigbar (grob 1–15 USD/Monat). Sie entscheiden nicht.

## Vergleich auf einen Blick

| Kriterium | Anthropic Claude | OpenAI | Google Gemini |
|---|---|---|---|
| Empfohlenes Modell | Opus 5.5 (`claude-opus-5-5`), günstiger: Sonnet 5.5 | GPT-6.2 Sol / GPT-6.2 Astra | Gemini 4 Argon, günstiger: Gemini 3.8 Flash |
| Preis Input/Output pro 1M Token | Opus 5.5: $4 / $20; Sonnet 5.5: $2 / $10 | Astra: $8 / $40; Sol: $2 / $10 | Argon: $4 / $20 ab 1.12.2026 (bis 30.11. $2 / $10); 3.8 Flash: $1,50 / $7,50 ab 1.1.2027 |
| Schema-Garantie | Ja, Constrained Decoding | Ja, Constrained Decoding (`strict`) | Nur syntaktisch gültiges JSON laut Doku |
| PDF nativ | Ja, Text + Seitenbild, 32 MB, 600 Seiten | Ja, Text + Seitenbild, 50 MB | Ja, 50 MB, 1.000 Seiten, 258 Token/Seite |
| EU-Verarbeitung | Nicht über die Claude API (nur `global`/`us`); ja über Bedrock EU-Geo | Ja, `eu.api.openai.com` (Freischaltung über Sales, +10 %) | Ja, über Agent Platform (ehem. Vertex AI) mit Regional- bzw. `eu`-Endpunkt |
| Kein Training | Ja (Commercial Terms) | Ja (Standard bei der API) | Ja, nur bei Paid Services bzw. Agent Platform |
| AVV/DPA | In den Commercial Terms enthalten, inkl. SCCs | DPA per Formular, inkl. SCCs | Paid Gemini API: Google-Processor-DPA; Agent Platform: CDPA |
| Offizielles Java-SDK | `anthropic-sdk-java` v3.12.0 | `openai-java` v4.111.0 | `java-genai` v2.6.0 |
| Spring AI 2.1 nativ strukturiert | Ja | Ja | Ja |
| Logprobs | Nein | Für Astra entfernt, nicht für Reasoning-Modelle | Für 3.x abgekündigt |

## 1. Strukturierte Ausgabe

**Claude.** Structured Outputs sind auf der Claude API, Bedrock, Google Cloud und Foundry stabil und für Opus 5.5, Sonnet 5.5 und Haiku 5.5 freigegeben. Die Doku sagt: „Claude returns valid JSON that matches your schema", „Guaranteed field types and required fields", und zwar über „constrained decoding". Grenzen: Objekte brauchen `additionalProperties: false`. Nicht unterstützt sind `minimum`/`maximum`/`multipleOf`, `minLength`/`maxLength`, rekursive Schemas und `oneOf` (stattdessen `anyOf`). `null` ist als Typ erlaubt. Das Java-SDK erzeugt das Schema aus einer Klasse (`outputConfig(MyClass.class)` → `StructuredMessage<T>`) und markiert dabei **alle Felder als required**. Optionale Werte werden deshalb als nullable modelliert. Der erste Aufruf mit einem neuen Schema dauert länger, weil die Grammatik kompiliert wird (Cache 24 h). **Einschränkung:** Citations lassen sich nicht mit `output_config.format` kombinieren (400). Belegstellen müssen deshalb als Schemafeld abgefragt werden.
Quellen: [Structured outputs](https://platform.claude.com/docs/en/build-with-claude/structured-outputs), claude-api-Skill (Stand 2026-11-03).

**OpenAI.** Structured Outputs „constrains completed, non-refusal model output to your supplied JSON Schema". Alle Felder müssen in `required` stehen, Optionalität läuft über `["string","null"]`, `additionalProperties: false` ist Pflicht. Unterstützt werden u. a. `pattern`, `minimum`/`maximum`, `minItems`/`maxItems`, `$defs` und rekursive `$ref`. Grenzen: 5.000 Properties, 10 Ebenen. Verweigerungen kommen als eigenes `refusal`-Feld, abgebrochene Antworten (`incomplete`) müssen geprüft werden.
Quelle: [Structured outputs](https://developers.openai.com/api/docs/guides/structured-outputs).

**Gemini.** `responseJsonSchema` akzeptiert eine Teilmenge von JSON Schema (`$defs`, `$ref`, `anyOf`, `minimum`/`maximum`, `enum` …). Die Doku sagt ausdrücklich: „While structured output guarantees syntactically correct JSON, it does not guarantee the values are semantically correct", und warnt, dass sehr große oder tief verschachtelte Schemas abgelehnt werden können. **(Auszug)**
Quelle: [Structured outputs](https://ai.google.dev/gemini-api/docs/structured-output).

**Folgerung.** Claude und OpenAI erzwingen das Schema beim Dekodieren. Bei Gemini ist das schwächer dokumentiert. Bei allen dreien gehören Bereichsprüfungen und Fachregeln ohnehin in die Backend-Validierung, wie es das Konzept vorsieht („Schema wird serverseitig definiert und validiert").

## 2. Input: PDF und Bilder

| | Claude | OpenAI | Gemini |
|---|---|---|---|
| Verarbeitung | Jede Seite wird als Bild **und** als extrahierter Text geliefert | Text **und** Seitenbilder (`detail`: `low`/`high`/`auto`, ab GPT-5.6 `high`) | Native Dokument-Vision |
| Größe | 32 MB pro Request | 50 MB pro Datei und Request | 50 MB pro PDF (inline oder Files API) **(Auszug)** |
| Seiten | 600 (100 bei Kontext < 1M) | keine Angabe | 1.000 **(Auszug)** |
| Token pro Seite | Text 1.500–3.000 + Bild max. 1.568 | abhängig von `detail` | 258 **(Auszug)** |
| Bilder (PNG/JPG) | ja (`image`-Block) | ja | ja |

Quellen: [Claude PDF support](https://platform.claude.com/docs/en/build-with-claude/pdf-support), [OpenAI PDF files](https://developers.openai.com/api/docs/guides/pdf-files), [Gemini document processing](https://ai.google.dev/gemini-api/docs/document-processing) **(Auszug)**.

Mehrseitige Rechnungen (typisch 1–3 Seiten) liegen bei allen weit unter den Grenzen. Hinweis zu Gemini: 258 Token pro Seite bedeutet eine niedrige Bildauflösung. Für kleine Schrift in Positionstabellen ist das ein Risiko, das in den Golden-Tests geprüft werden sollte. Bei OpenAI mit EU-Residenz ist zu beachten: Die Files API wird nicht regional verarbeitet. Dokumente deshalb **base64 inline** senden ([Data residency](https://developers.openai.com/api/docs/guides/data-residency)).

## 3. Genauigkeit bei Zahlen und deutschen Formaten

- **Es gibt keine belastbare Primärquelle**, die Anbieter bei deutschen Lieferantenrechnungen (Dezimalkomma, „10KG", „6x1L") vergleicht. Die Herstellerangaben beschreiben nur allgemeine Vision- und Dokumentfähigkeiten. Die Entscheidung muss deshalb über den **synthetischen Korpus mit Golden-Tests** abgesichert werden (Karte: „Teststrategie").
- Die Pipelines von Claude und OpenAI geben dem Modell Textschicht **und** Seitenbild. Das hilft bei PDFs mit Textschicht, wo Ziffern dann nicht aus Pixeln gelesen werden müssen.
- **Designempfehlung, unabhängig vom Anbieter:** Das LLM soll Zahlen **so ausgeben, wie sie gedruckt sind** (z. B. `"29,00"`, `"10KG"`, `"6x1L"`), zusätzlich die normalisierte Interpretation (Menge, Einheit, Gebindeinhalt). Das Backend parst Dezimalkomma und Einheiten deterministisch mit `BigDecimal` und vergleicht beides. So bleibt die Herkunft nachvollziehbar, Gleitkommafehler im JSON entfallen, und es passt zum Leitprinzip „Berechnungen deterministisch im Backend".
- Ein höherer Reasoning-Aufwand (Claude `effort`, OpenAI reasoning effort) kostet hier kaum etwas. Für Extraktion ist `high` ein sinnvoller Startpunkt, im Korpus kalibrieren. Opus 5.5 steht standardmäßig auf `medium` und muss deshalb explizit gesetzt werden.

## 4. Kosten (grobe Größenordnung)

Annahme pro Rechnung: 2 Seiten, ca. 10.000 Input-Token (Seitentext + Seitenbild + Prompt/Schema) und ca. 5.000 Output-Token (JSON + Reasoning). Die Tokenizer der Anbieter zählen unterschiedlich, die Zahlen sind deshalb nur Größenordnungen.

| Modell | $/Rechnung | 30/Monat | 100/Monat |
|---|---|---|---|
| Claude Opus 5.5 ($4/$20) | ~0,14 | ~4 $ | ~14 $ |
| Claude Sonnet 5.5 ($2/$10) | ~0,07 | ~2 $ | ~7 $ |
| GPT-6.2 Astra ($8/$40) | ~0,28 | ~8 $ | ~28 $ |
| GPT-6.2 Sol ($2/$10) | ~0,07 | ~2 $ | ~7 $ |
| Gemini 4 Argon ($4/$20 ab Dez.) | ~0,14 | ~4 $ | ~14 $ |
| Gemini 3.8 Flash ($1,50/$7,50) | ~0,05 | ~1,5 $ | ~5 $ |

Aufschläge: Claude `inference_geo: "us"` ×1,1. OpenAI-Datenresidenz +10 % für Modelle ab 5.3.2026. Agent Platform regional ca. +10 % (Argon $2,20 statt $2,00 Input). Batch-APIs halbieren den Preis, lohnen bei dieser Menge aber nicht.
Quellen: claude-api-Skill (Preistabelle Stand 2026-11-03) und [Claude pricing](https://platform.claude.com/docs/en/about-claude/pricing), [OpenAI models](https://developers.openai.com/api/docs/models), [Gemini pricing](https://ai.google.dev/gemini-api/docs/pricing) **(Auszug)**, [Agent Platform pricing](https://docs.cloud.google.com/vertex-ai/generative-ai/pricing) **(Auszug)**.

## 5. Datenschutz (AVV/DPA, EU, Training, Aufbewahrung)

**Anthropic (Claude API)**
- **DPA:** Der Data Processing Addendum mit SCCs (Module 2/3, UK- und Swiss-Addendum) ist automatisch Teil der Commercial Terms. Anthropic ist Auftragsverarbeiter. ([DPA-Hilfeartikel](https://privacy.claude.com/en/articles/7996862-how-do-i-view-and-sign-your-data-processing-addendum-dpa), [Legal Center](https://www.anthropic.com/legal))
- **Training:** „Retained data is never used for model training without your express permission." ([API and data retention](https://platform.claude.com/docs/en/manage-claude/api-and-data-retention))
- **Aufbewahrung:** „Conversation content … is not retained by default". Ausnahme sind die Covered Models (Fable/Mythos), die 30 Tage aufbewahren. **Opus 5.5 und Sonnet 5.5 sind keine Covered Models.** Bei Flagging durch Trust & Safety ist eine Aufbewahrung von bis zu 2 Jahren möglich. ZDR gibt es auf Anfrage. Files API und Batches speichern Daten, deshalb PDFs **inline** senden. (gleiche Quelle)
- **EU:** Auf der Claude API gibt es nur `inference_geo` `"global"` (Standard) oder `"us"`. Die Workspace-Geo ist nur `"us"`. Eine EU-Verarbeitung ist dort **nicht** möglich. ([Data residency](https://platform.claude.com/docs/en/manage-claude/data-residency)) **EU-Weg:** Amazon Bedrock mit EU-Geo-Inference-Profil `eu.anthropic.claude-opus-5-5`, das in EU-Regionen routet (Frankfurt, Stockholm, Mailand, Spanien, Irland, Paris). AWS ist dann Auftragsverarbeiter. ([Bedrock-Modellkarte Opus 5.5](https://docs.aws.amazon.com/bedrock/latest/userguide/model-card-anthropic-claude-opus-5-5.html). Achtung: Die Regionstabelle von AWS widerspricht der Modellkarte noch, deshalb mit `GetInferenceProfile` prüfen.)

**OpenAI**
- **DPA:** Per Formular für die API, mit SCCs. ([DPA](https://openai.com/policies/data-processing-addendum/), [Enterprise privacy](https://openai.com/enterprise-privacy/))
- **Training:** „data sent to the OpenAI API is not used to train or improve OpenAI models" (außer bei Opt-in).
- **Aufbewahrung:** Abuse-Monitoring-Logs bis zu 30 Tage. Der Application State der Responses API wird standardmäßig 30 Tage gespeichert (`store: false` setzen). ZDR ist möglich (Freigabe nötig). ([Your data](https://developers.openai.com/api/docs/guides/your-data))
- **EU:** Regionale Verarbeitung in Europa (EEA + Schweiz) über `eu.api.openai.com`. GPT-6.2 Astra/Sol und GPT-6.1/6 unterstützen EU-Residenz für die Responses API. Voraussetzung ist ein eigenes, berechtigtes Projekt über Sales, mit 10 % Aufschlag. Bild-Input braucht eine zusätzliche Freigabe (relevant für Scans und Fotos). ([Data residency](https://developers.openai.com/api/docs/guides/data-residency))

**Google Gemini**
- **Gemini API (AI Studio):** Kein Training nur bei **Paid Services** (Cloud-Projekt mit aktivem Billing). Logging dann „for a limited period" nur zur Missbrauchserkennung. Verarbeitung unter dem Google-DPA für Produkte, bei denen Google Auftragsverarbeiter ist. Für EEA-Nutzer gilt nur Paid. Für garantiertes ZDR oder Enterprise-DPAs verweist Google selbst auf Vertex AI. **(Auszug)** ([Terms](https://ai.google.dev/gemini-api/terms), [ZDR](https://ai.google.dev/gemini-api/docs/zdr))
- **Agent Platform (ehem. Vertex AI):** Trainingsverbot nach Service Specific Terms §18, CDPA. Regionale Endpunkte halten die ML-Verarbeitung im jeweiligen Multi-Region-Gebiet, `eu`-Multi-Region über `aiplatform.eu.rep.googleapis.com`. Ob es pro Modell eine In-Region-Verarbeitung gibt, ist modellabhängig und für Argon/3.8 Flash nicht verifiziert. **(Auszug)** ([Data residency](https://docs.cloud.google.com/gemini-enterprise-agent-platform/resources/data-residency))

**Bewertung für dieses Projekt.** Die Rechnungen stammen von Lieferanten (B2B). Personenbezogene Daten sind höchstens Ansprechpartner, Namen oder IBANs von Einzelunternehmern. Mit DPA, ohne Training und ohne standardmäßige Speicherung der Inhalte ist der Claude-API-Weg vertretbar. Wer EU-Verarbeitung verlangt, wechselt hinter derselben Schnittstelle auf Bedrock EU oder OpenAI EU. Ob EU-Verarbeitung Pflicht ist, sollte der Nutzer festlegen (Kandidat für eine ADR).

## 6. Java-Anbindung

| | Offizielles SDK (letztes Release) | Spring AI 2.1 | LangChain4j 1.24 |
|---|---|---|---|
| Anthropic | `anthropics/anthropic-sdk-java` v3.12.0 (2026-11-20). Klassenbasiertes Structured Output, `Base64PdfSource`, Bedrock-/Vertex-Backends | `spring-ai-anthropic` (Input: Text, PDF, Bild), native strukturierte Ausgabe | `langchain4j-anthropic`, unterstützt `RESPONSE_FORMAT_JSON_SCHEMA` (Code, Tutorial-Doku hinkt hinterher) |
| OpenAI | `openai/openai-java` v4.111.0 (2026-11-20) | `spring-ai-openai` (Chat Completions + Responses API, PDF) | `langchain4j-open-ai`, `-open-ai-official` |
| Google | `googleapis/java-genai` v2.6.0 (2026-11-18) | `spring-ai-google-genai` (PDF, Bild) | `langchain4j-google-ai-gemini`, `-google-genai`, `-vertex-ai-gemini` |
| Bedrock (Claude EU) | Anthropic-SDK mit `BedrockMantleBackend` | `spring-ai-bedrock-converse` (native strukturierte Ausgabe) | `langchain4j-bedrock` |

Spring AI 2.1: `.entity(Cls.class, spec -> spec.useProviderStructuredOutput())` funktioniert portabel für OpenAI, Anthropic, Bedrock Converse und Google GenAI. Es ist aber **standardmäßig aus**, und die Doku warnt vor nur teilweiser Schema-Unterstützung. Quellen: Repositories auf GitHub ([spring-ai native.adoc](https://github.com/spring-projects/spring-ai/blob/main/spring-ai-docs/src/main/antora/modules/ROOT/pages/structured-output/native.adoc), [comparison.adoc](https://github.com/spring-projects/spring-ai/blob/main/spring-ai-docs/src/main/antora/modules/ROOT/pages/integrations/models/comparison.adoc), [langchain4j structured-outputs.md](https://github.com/langchain4j/langchain4j/blob/main/docs/docs/tutorials/structured-outputs.md)). Release-Stände per GitHub-API.

**Folgerung.** Alle drei sind gut angebunden. Die austauschbare Schnittstelle sollte ein **eigenes, schmales Interface** sein (z. B. `InvoiceExtractor.extract(Document) → ExtractionResult`). Ob dahinter Spring AI oder das native SDK steht, ist ein Implementierungsdetail. Das native SDK gibt direkten Zugriff auf `effort`, `stop_reason`/Refusal und Usage. Die Framework-Wahl gehört in das Stack-Ticket.

## Confidence

| Anbieter | Token-Logprobs | Quelle |
|---|---|---|
| Claude | Nicht angeboten | Messages API ohne Logprobs-Parameter (claude-api-Skill) |
| OpenAI | Für GPT-6 Astra entfernt („does not support … logprobs"). Für Reasoning-Modelle generell nicht verfügbar | [Changelog 2026-09-03](https://developers.openai.com/api/docs/changelog) |
| Gemini | `responseLogprobs`/`logprobs` „deprecated for Gemini 3.x models and will soon be completely deprecated" **(Auszug)** | [Agent Platform inference reference](https://docs.cloud.google.com/gemini-enterprise-agent-platform/reference/models/inference) |

Selbst wo Logprobs existierten, wären sie für Feldwerte nur bedingt brauchbar: Sie messen die Wahrscheinlichkeit einzelner Token, nicht die eines Feldes. OpenAIs neue Decisions API liefert zwar `confidence`, ist aber nicht als kalibriert beschrieben, gibt es nur für `gpt-6-luna`, verarbeitet keine PDFs und ist für Ja/Nein- und Auswahlfragen gedacht, nicht für Extraktion ([Decisions](https://developers.openai.com/api/docs/guides/decisions)).

**Empfohlener Ansatz: zusammengesetzte Konfidenz pro Feld bzw. Position, im Backend berechnet**
1. **Rechenproben (stärkstes Signal):** Menge × Einzelpreis = Positionssumme. Summe der Positionen = Netto. Netto + USt je Satz = Brutto. USt-Sätze ∈ {7 %, 19 %, 0 %}. Fehlschlag → Prüfung.
2. **Belegstellen-Abgleich:** Das Schema verlangt pro Wert den **wörtlich gedruckten Text** (`rawText`). Bei PDFs mit Textschicht prüft das Backend, ob dieser String im extrahierten Text vorkommt. Kein Treffer → Verdacht auf Halluzination.
3. **Format-Parsing:** Deutsches Dezimalformat, Einheiten- und Gebindemuster („10KG", „6x1L") parst das Backend deterministisch. Weicht die normalisierte LLM-Interpretation davon ab → Prüfung.
4. **Selbst gemeldete Unsicherheit (schwaches Signal):** Ein Feld `uncertain: boolean` + `note` pro Position, vom Modell gesetzt bei unleserlichen oder mehrdeutigen Stellen. Nur als zusätzlicher Auslöser verwenden, nie als Freigabegrund. Ein numerischer „confidenceScore 0,97" des Modells ist nicht kalibriert.
5. **Optional bei Bedarf:** Zweitextraktion (anderes Modell oder zweiter Lauf) für Pflichtfelder (Rechnungsnummer, Summen). Abweichungen gehen in die Prüfung. Bei 30 Rechnungen/Monat kostet das kaum etwas.

Daraus ergibt sich eine Ampel bzw. ein Score. Die Schwellen werden am synthetischen Korpus kalibriert (Teststrategie). Das `confidenceScore` aus Konzept §4.6 sollte deshalb **nicht vom LLM kommen**, sondern aus diesen Regeln abgeleitet werden. Das gehört ins Domänenmodell bzw. Grilling.

## Lokale Modelle (später)

Für eine spätere Option kommt z. B. Ollama in Frage. Spring AI unterstützt es mit nativer strukturierter Ausgabe, warnt aber vor Instabilität bei Reasoning-Modellen (Qwen3), die Denkspuren statt JSON liefern ([native.adoc](https://github.com/spring-projects/spring-ai/blob/main/spring-ai-docs/src/main/antora/modules/ROOT/pages/structured-output/native.adoc)). Lokale Modelle sind für jetzt nicht Teil der Empfehlung. Die schmale Schnittstelle und die Golden-Tests machen einen späteren Vergleich billig.

## Offene Punkte / Risiken

- **Gemini-Angaben** konnten nur über Suchauszüge belegt werden (Firewall). Vor einer ADR direkt prüfen.
- **EU-Verarbeitungspflicht** ist eine Nutzerentscheidung. Sie bestimmt Claude API vs. Bedrock EU.
- **Bedrock-EU-Verfügbarkeit von Opus 5.5:** Modellkarte und Regionstabelle von AWS widersprechen sich.
- **Modellwechsel:** Alle Anbieter bringen im Monatstakt neue Versionen. Modell-ID in die Konfiguration, und jeder Wechsel läuft durch die Golden-Tests.
- **Refusals:** Claude Opus 5.5 kann mit `stop_reason: "refusal"` antworten, OpenAI mit `refusal`. Beides muss als „manuelle Prüfung" behandelt werden, nicht als Fehler-Crash.
