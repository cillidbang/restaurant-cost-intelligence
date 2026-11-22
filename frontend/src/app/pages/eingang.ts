import { Component, DestroyRef, inject, signal } from '@angular/core';
import { DocumentsService } from '../api/api/documents.service';
import { DocumentSummary } from '../api/model/documentSummary';
import { UploadZone } from '../documents/upload-zone';
import { DocumentTable } from '../documents/document-table';
import { LlmBanner } from '../shared/llm-banner';

/**
 * Eingang: Upload und alle offenen Belege, zuerst blockierte, dann mit Warnungen, dann freigabebereite (FR-UI-1);
 * fragt alle 2 s nach, solange etwas verarbeitet wird.
 */
@Component({
  selector: 'app-eingang',
  imports: [UploadZone, DocumentTable, LlmBanner],
  template: `
    <h1>Eingang</h1>
    <app-llm-banner />
    <app-upload-zone (uploaded)="load()" />
    <h2>Offene Belege</h2>
    <app-document-table [documents]="documents()" [counts]="counts()" empty="Keine offenen Belege." />
    @if (autoApproved().length) {
      <h2>Automatisch freigegeben</h2>
      <app-document-table [documents]="autoApproved()" />
    }
  `,
})
export class Eingang {
  private readonly api = inject(DocumentsService);
  protected readonly documents = signal<DocumentSummary[]>([]);
  protected readonly autoApproved = signal<DocumentSummary[]>([]);
  protected readonly counts = signal<Record<number, { blocking: number; unseenWarnings: number }>>({});
  private timer?: ReturnType<typeof setTimeout>;

  constructor() {
    this.load();
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  load(): void {
    clearTimeout(this.timer);
    this.api.listDocuments({ status: new Set(['APPROVED']) }).subscribe((docs) =>
      this.autoApproved.set(docs.filter((d) => d.autoApproved).slice(0, 20)),
    );
    this.api.listInbox().subscribe((items) => {
      const docs = items.map((i) => i.document);
      const counts: Record<number, { blocking: number; unseenWarnings: number }> = {};
      items.forEach((i) => (counts[i.document.id] = { blocking: i.blocking, unseenWarnings: i.unseenWarnings }));
      this.counts.set(counts);
      this.documents.set(docs);
      if (docs.some((d) => d.status === 'UPLOADED' || d.status === 'PROCESSING')) {
        this.timer = setTimeout(() => this.load(), 2000);
      }
    });
  }
}
