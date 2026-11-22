import { Component, input } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { DocumentSummary } from '../api/model/documentSummary';
import { statusLabel } from '../shared/status';

@Component({
  selector: 'app-document-table',
  imports: [RouterLink, DatePipe, CurrencyPipe],
  template: `
    <table class="data">
      <thead>
        <tr><th>Supplier</th><th>Nummer</th><th>Datum</th><th class="num">Brutto</th><th>Status</th>@if (counts()) { <th>Offen</th> }<th>Datei</th><th>Hochgeladen</th></tr>
      </thead>
      <tbody>
        @for (d of documents(); track d.id) {
          <tr>
            <td><a [routerLink]="link(d)">{{ d.supplierName || '–' }}</a></td>
            <td>{{ d.documentNumber || '–' }}</td>
            <td>{{ d.documentDate | date: 'dd.MM.yyyy' }}</td>
            <td class="num">{{ d.totalGross | currency: 'EUR' }}</td>
            <td><span class="status {{ d.status }}">{{ label(d.status) }}</span>
              @if (d.status === 'PROCESSING' || d.status === 'UPLOADED') { <span class="muted step">{{ d.progressStep }}</span> }
              @if (d.status === 'FAILED') { <span class="step fail">{{ d.failureMessage }}</span> }
              @if (d.autoApproved) { <span class="muted step">automatisch</span> }
            </td>
            @if (counts(); as c) {
              <td>
                @if (c[d.id]?.blocking) { <span class="sev BLOCKING">{{ c[d.id].blocking }} blockierend</span> }
                @if (c[d.id]?.unseenWarnings) { <span class="sev WARNING">{{ c[d.id].unseenWarnings }} Warnungen</span> }
                @if (d.status === 'IN_REVIEW' && !c[d.id]?.blocking && !c[d.id]?.unseenWarnings) { <span class="sev ok">freigabebereit</span> }
              </td>
            }
            <td><a [routerLink]="link(d)">{{ d.originalName }}</a></td>
            <td>{{ d.uploadedAt | date: 'dd.MM.yyyy HH:mm' }}</td>
          </tr>
        } @empty {
          <tr><td colspan="7" class="muted">{{ empty() }}</td></tr>
        }
      </tbody>
    </table>
  `,
  styles: `
    .status { font-size: 12px; padding: 1px 8px; border-radius: 9px; background: #eee; white-space: nowrap; }
    .status.FAILED, .status.REJECTED { background: var(--red-bg); color: var(--red); }
    .status.IN_REVIEW { background: var(--yellow-bg); color: var(--yellow); }
    .status.APPROVED { background: var(--green-bg); color: var(--green); }
    .step { display: block; font-size: 12px; } .fail { color: var(--red); }
    .sev.ok { background: var(--green-bg); color: var(--green); }
  `,
})
export class DocumentTable {
  readonly documents = input.required<DocumentSummary[]>();
  readonly empty = input('Keine Belege.');
  /** Offene Befunde je Beleg (nur im Eingang). */
  readonly counts = input<Record<number, { blocking: number; unseenWarnings: number }> | null>(null);
  protected readonly label = statusLabel;

  protected link(d: DocumentSummary): (string | number)[] {
    return d.status === 'APPROVED' || d.status === 'REJECTED' ? ['/belege', d.id] : ['/pruefung', d.id];
  }
}
