import { Component, effect, inject, input, signal } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { DocumentsService } from '../api/api/documents.service';
import { DocumentSummary } from '../api/model/documentSummary';
import { OriginalViewer } from '../documents/original-viewer';
import { statusLabel } from '../shared/status';

@Component({
  selector: 'app-beleg-detail',
  imports: [RouterLink, DatePipe, CurrencyPipe, OriginalViewer],
  template: `
    <p><a routerLink="/belege">← Belege</a></p>
    @if (doc(); as d) {
      <h1>{{ d.supplierName || d.originalName }}</h1>
      <div class="card meta">
        <div><span class="muted">Status</span> {{ label(d.status) }}</div>
        <div><span class="muted">Belegnummer</span> {{ d.documentNumber || '–' }}</div>
        <div><span class="muted">Datum</span> {{ (d.documentDate | date: 'dd.MM.yyyy') || '–' }}</div>
        <div><span class="muted">Brutto</span> {{ (d.totalGross | currency: 'EUR') || '–' }}</div>
        <div><span class="muted">Datei</span> {{ d.originalName }}</div>
        <div><span class="muted">Hochgeladen</span> {{ d.uploadedAt | date: 'dd.MM.yyyy HH:mm' }}</div>
        <div><a [routerLink]="['/pruefung', d.id]">Positionen und Prüfung</a> · <a [routerLink]="['/protokoll']" [queryParams]="{ objectType: 'PurchaseDocument', objectId: d.id }">Verlauf</a></div>
      </div>
      <app-original-viewer [documentId]="d.id" [mediaType]="d.mediaType" />
    } @else if (error()) {
      <div class="error">{{ error() }}</div>
    }
  `,
  styles: `.meta { display: flex; flex-wrap: wrap; gap: 8px 24px; } .meta .muted { display: block; font-size: 11px; }`,
})
export class BelegDetail {
  private readonly api = inject(DocumentsService);
  readonly id = input.required<string>();
  protected readonly doc = signal<DocumentSummary | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly label = statusLabel;

  constructor() {
    effect(() => {
      this.api.getDocument({ id: Number(this.id()) }).subscribe({
        next: (d) => this.doc.set(d),
        error: () => this.error.set('Beleg nicht gefunden.'),
      });
    });
  }
}
