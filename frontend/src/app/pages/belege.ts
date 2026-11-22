import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { DocumentsService } from '../api/api/documents.service';
import { DocumentSummary } from '../api/model/documentSummary';
import { DocumentTable } from '../documents/document-table';
import { ALL_STATUSES, statusLabel } from '../shared/status';

/** Belegarchiv mit Suche nach Supplier, Nummer, Zeitraum und Status (FR-UI-10). */
@Component({
  selector: 'app-belege',
  imports: [FormsModule, DocumentTable],
  template: `
    <h1>Belege</h1>
    <div class="toolbar">
      <input placeholder="Supplier oder Belegnummer" [(ngModel)]="q" (keyup.enter)="load()" />
      <label>von <input type="date" [(ngModel)]="from" /></label>
      <label>bis <input type="date" [(ngModel)]="to" /></label>
      <select [(ngModel)]="status">
        <option value="">alle Status</option>
        @for (s of statuses; track s) {
          <option [value]="s">{{ label(s) }}</option>
        }
      </select>
      <button (click)="load()">Suchen</button>
    </div>
    <app-document-table [documents]="documents()" />
  `,
})
export class Belege {
  private readonly api = inject(DocumentsService);
  protected readonly documents = signal<DocumentSummary[]>([]);
  protected readonly statuses = ALL_STATUSES;
  protected readonly label = statusLabel;
  protected q = '';
  protected from = '';
  protected to = '';
  protected status = '';

  constructor() {
    this.q = inject(ActivatedRoute).snapshot.queryParamMap.get('q') ?? '';
    this.load();
  }

  load(): void {
    this.api
      .listDocuments({
        q: this.q || undefined,
        from: this.from || undefined,
        to: this.to || undefined,
        status: this.status ? new Set([this.status as DocumentSummary['status']]) : undefined,
      })
      .subscribe((d) => this.documents.set(d));
  }
}
