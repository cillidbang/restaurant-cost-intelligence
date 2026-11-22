import { Component, DestroyRef, inject, signal } from '@angular/core';
import { DocumentsService } from '../api/api/documents.service';
import { DocumentSummary } from '../api/model/documentSummary';
import { UploadZone } from '../documents/upload-zone';
import { DocumentTable } from '../documents/document-table';

const OPEN: DocumentSummary['status'][] = ['UPLOADED', 'PROCESSING', 'IN_REVIEW', 'FAILED'];

/** Eingang: Upload und alle noch nicht abgeschlossenen Belege (FR-UI-1); fragt alle 2 s nach, solange etwas verarbeitet wird. */
@Component({
  selector: 'app-eingang',
  imports: [UploadZone, DocumentTable],
  template: `
    <h1>Eingang</h1>
    <app-upload-zone (uploaded)="load()" />
    <h2>Offene Belege</h2>
    <app-document-table [documents]="documents()" empty="Keine offenen Belege." />
  `,
})
export class Eingang {
  private readonly api = inject(DocumentsService);
  protected readonly documents = signal<DocumentSummary[]>([]);
  private timer?: ReturnType<typeof setTimeout>;

  constructor() {
    this.load();
    inject(DestroyRef).onDestroy(() => clearTimeout(this.timer));
  }

  load(): void {
    clearTimeout(this.timer);
    this.api.listDocuments({ status: new Set(OPEN) }).subscribe((docs) => {
      this.documents.set(docs);
      if (docs.some((d) => d.status === 'UPLOADED' || d.status === 'PROCESSING')) {
        this.timer = setTimeout(() => this.load(), 2000);
      }
    });
  }
}
