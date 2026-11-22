import { Component, inject, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DocumentsService } from '../api/api/documents.service';
import { UploadResult } from '../api/model/uploadResult';

/** Upload per Drag & Drop oder Dateiauswahl, mehrere Dateien auf einmal (FR-DOC-1). */
@Component({
  selector: 'app-upload-zone',
  imports: [RouterLink],
  template: `
    <label class="zone" [class.over]="over()" (dragover)="drag($event, true)" (dragleave)="drag($event, false)"
      (drop)="drop($event)">
      <input type="file" multiple accept=".pdf,.jpg,.jpeg,.png,.xml,application/pdf,image/*,application/xml,text/xml"
        (change)="pick($event)" hidden />
      <strong>Belege hier ablegen</strong> oder klicken zum Auswählen
      <span class="muted">PDF, JPG, PNG oder ZUGFeRD-/XRechnung-XML</span>
    </label>
    @if (busy()) {
      <p class="muted">Wird hochgeladen …</p>
    }
    @if (results().length) {
      <ul class="results">
        @for (r of results(); track $index) {
          <li [class]="r.outcome">
            {{ r.fileName }}:
            @switch (r.outcome) {
              @case ('CREATED') { angelegt }
              @case ('DUPLICATE') { bereits vorhanden – <a [routerLink]="['/belege', r.documentId]">Beleg {{ r.documentId }}</a> }
              @default { {{ r.message }} }
            }
          </li>
        }
      </ul>
    }
    @if (error()) {
      <div class="error">{{ error() }}</div>
    }
  `,
  styles: `
    .zone { display: flex; flex-direction: column; gap: 4px; align-items: center; justify-content: center; padding: 26px;
      border: 2px dashed var(--line); border-radius: 10px; background: var(--panel); cursor: pointer; text-align: center; }
    .zone.over { border-color: var(--accent); background: var(--accent-bg); }
    .results { margin: 10px 0 0; padding-left: 18px; }
    .DUPLICATE { color: var(--yellow); }
    .REJECTED { color: var(--red); }
  `,
})
export class UploadZone {
  private readonly api = inject(DocumentsService);
  readonly uploaded = output<UploadResult[]>();
  protected readonly over = signal(false);
  protected readonly busy = signal(false);
  protected readonly results = signal<UploadResult[]>([]);
  protected readonly error = signal<string | null>(null);

  drag(event: DragEvent, over: boolean): void {
    event.preventDefault();
    this.over.set(over);
  }

  drop(event: DragEvent): void {
    event.preventDefault();
    this.over.set(false);
    this.send(Array.from(event.dataTransfer?.files ?? []));
  }

  pick(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.send(Array.from(input.files ?? []));
    input.value = '';
  }

  private send(files: File[]): void {
    if (!files.length) {
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.api.uploadDocuments({ files }).subscribe({
      next: (r) => {
        this.results.set(r);
        this.busy.set(false);
        this.uploaded.emit(r);
      },
      error: () => {
        this.busy.set(false);
        this.error.set('Upload fehlgeschlagen. Ist die Datei größer als 50 MB?');
      },
    });
  }
}
