import { Component, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { SettingsService } from '../api/api/settings.service';
import { DocumentsService } from '../api/api/documents.service';
import { CorrectionRate } from '../api/model/correctionRate';
import { errorMessage } from '../shared/errors';
import { parseDecimal } from '../shared/units';

const FIELD_LABEL: Record<string, string> = {
  quantity: 'Menge', unit: 'Einheit', netUnitPrice: 'Einzelpreis', netTotalPrice: 'Betrag', grossUnitPrice: 'Einzelpreis brutto',
  grossTotalPrice: 'Betrag brutto', taxRate: 'Steuersatz', kind: 'Positionsart', ingredientId: 'Zutat', description: 'Bezeichnung',
  articleNumber: 'Artikelnummer', packageCount: 'Gebinde-Anzahl', packageContent: 'Gebinde-Inhalt', packageUnit: 'Gebinde-Einheit',
  documentNumber: 'Belegnummer', documentDate: 'Belegdatum', supplierName: 'Supplier', totalNet: 'Netto', totalTax: 'Steuer',
  totalGross: 'Brutto', taxes: 'Steueraufstellung', dueDate: 'Fälligkeit', deliveryDate: 'Lieferdatum',
};

/** Systemeinstellungen und Korrekturquote der Extraktion (FR-UI-15, FR-AUD-2). */
@Component({
  selector: 'app-einstellungen',
  imports: [FormsModule, DecimalPipe],
  template: `
    <h1>Einstellungen</h1>
    @if (error()) { <div class="error">{{ error() }}</div> }
    @if (saved()) { <div class="ok">{{ saved() }}</div> }
    <div class="card form">
      <label class="check">
        <input type="checkbox" [ngModel]="autoApproval" (ngModelChange)="autoApproval = $event; save('autoApprovalEnabled', $event ? 'true' : 'false')" />
        <span><strong>Auto-Freigabe</strong><br />
          <span class="muted">Rechnungen werden ohne Prüfung freigegeben, wenn sie als ZUGFeRD-XML oder Text-PDF von einem Supplier kommen,
          der schon einmal manuell freigegeben wurde, keinen Befund haben und jede Warenposition über einen Alias zugeordnet ist.</span></span>
      </label>
      <label>Betrachtungszeitraum des Kalkulationspreises (Tage)
        <input class="num" [(ngModel)]="windowDays" (change)="save('priceWindowDays', windowDays)" />
      </label>
      <label>Ziel-Wareneinsatzquote (%), je Gericht überschreibbar
        <input class="num" [(ngModel)]="target" (change)="save('targetCostRatio', percent(target))" />
      </label>
      <label>„Auffälliger Preis“ ab Abweichung vom Kalkulationspreis (%)
        <input class="num" [(ngModel)]="outlier" (change)="save('priceOutlierThreshold', percent(outlier))" />
      </label>
      <p class="muted">Höchstens 2 Belege werden gleichzeitig verarbeitet (Umgebungsvariable <code>RCI_MAX_PARALLEL_JOBS</code>, wirkt nach Neustart).</p>
    </div>

    <h2>Korrekturquote der Extraktion</h2>
    <p class="muted">Wie oft Felder automatisch erfasster Belege vor der Freigabe korrigiert wurden – je Formatklasse.
      Steigt eine Quote nach einem Prompt- oder Modellwechsel, lohnt ein Blick in die Golden-Tests.</p>
    <table class="data">
      <thead><tr><th>Format</th><th>Feld</th><th class="num">Korrekturen</th><th class="num">Bezug</th><th class="num">Quote</th></tr></thead>
      <tbody>
        @for (r of rates(); track $index) {
          <tr><td>{{ r.sourceFormat }}</td><td>{{ label(r.field) }}</td><td class="num">{{ r.corrections }}</td>
            <td class="num">{{ r.opportunities }}</td><td class="num">{{ r.rate * 100 | number: '1.1-1' }} %</td></tr>
        } @empty { <tr><td colspan="5" class="muted">Noch keine Korrekturen an freigegebenen Belegen.</td></tr> }
      </tbody>
    </table>
  `,
  styles: `
    .form { display: flex; flex-direction: column; gap: 14px; max-width: 760px; }
    .form label { display: flex; flex-direction: column; gap: 4px; }
    .form label.check { flex-direction: row; gap: 10px; align-items: flex-start; }
    .form input.num { width: 110px; }
    .ok { background: var(--green-bg); color: var(--green); padding: 8px 12px; border-radius: 6px; margin-bottom: 12px; }
  `,
})
export class Einstellungen {
  private readonly api = inject(SettingsService);
  private readonly documents = inject(DocumentsService);
  protected readonly rates = signal<CorrectionRate[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly saved = signal<string | null>(null);
  protected autoApproval = false;
  protected windowDays = '';
  protected target = '';
  protected outlier = '';

  constructor() {
    this.api.getSettings().subscribe((s) => this.apply(s));
    this.documents.listCorrectionRates().subscribe((r) => this.rates.set(r));
  }

  private apply(s: Record<string, string>): void {
    this.autoApproval = s['autoApprovalEnabled'] === 'true';
    this.windowDays = s['priceWindowDays'];
    this.target = String(Math.round(Number(s['targetCostRatio']) * 1000) / 10).replace('.', ',');
    this.outlier = String(Math.round(Number(s['priceOutlierThreshold']) * 1000) / 10).replace('.', ',');
  }

  protected percent(v: string): string {
    const n = parseDecimal(v);
    return n == null ? '' : String(n / 100);
  }

  protected label(field: string): string {
    return FIELD_LABEL[field] ?? field;
  }

  save(key: string, value: string): void {
    this.error.set(null);
    this.api.updateSetting({ key, settingInput: { value } }).subscribe({
      next: (s) => {
        this.apply(s);
        this.saved.set('Gespeichert.');
        setTimeout(() => this.saved.set(null), 2000);
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.api.getSettings().subscribe((s) => this.apply(s));
      },
    });
  }
}
