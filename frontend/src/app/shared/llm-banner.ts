import { Component, inject, signal } from '@angular/core';
import { SystemService } from '../api/api/system.service';
import { LlmStatus } from '../api/model/llmStatus';

/** Deutlicher Hinweis, wenn die KI-Extraktion mangels API-Schlüssel aus ist. */
@Component({
  selector: 'app-llm-banner',
  template: `
    @if (status(); as s) {
      @if (!s.available) {
        <div class="banner">
          <strong>KI-Extraktion ist aus.</strong> Für den Anbieter <code>{{ s.provider }}</code> ist kein API-Schlüssel gesetzt.
          PDFs, Scans und Fotos werden deshalb nicht gelesen, sondern als leere Entwürfe zur Erfassung von Hand angelegt
          (nur ZUGFeRD/XRechnung funktioniert ohne KI).
          <br />Abhilfe: in der Datei <code>.env</code> im Projektordner <code>{{ s.keyVariable }}=…</code> eintragen
          @if (s.provider === 'openai') { (und <code>RCI_LLM_PROVIDER=openai</code>) }
          und <code>docker compose up -d</code> ausführen; danach bei betroffenen Belegen „Erneut verarbeiten“.
        </div>
      }
    }
  `,
  styles: `
    .banner { background: var(--yellow-bg); color: #6b4300; border: 1px solid #f0c060; padding: 10px 14px; border-radius: 8px; margin-bottom: 14px; line-height: 1.5; }
    code { background: #fff8; padding: 0 4px; border-radius: 3px; }
  `,
})
export class LlmBanner {
  protected readonly status = signal<LlmStatus | null>(null);

  constructor() {
    inject(SystemService).getLlmStatus().subscribe({ next: (s) => this.status.set(s), error: () => this.status.set(null) });
  }
}
