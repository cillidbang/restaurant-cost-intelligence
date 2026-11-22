import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuditService } from '../api/api/audit.service';
import { AuditEntry } from '../api/model/auditEntry';
import { prettyJson } from '../shared/json';

/** Globales Änderungsprotokoll mit Filter (FR-UI-15). */
@Component({
  selector: 'app-protokoll',
  imports: [DatePipe, FormsModule],
  template: `
    <h1>Änderungsprotokoll</h1>
    <div class="toolbar">
      <input placeholder="Objekttyp" [(ngModel)]="objectType" (keyup.enter)="load()" />
      <input placeholder="Objekt-ID" [(ngModel)]="objectId" (keyup.enter)="load()" />
      <input placeholder="Aktion" [(ngModel)]="action" (keyup.enter)="load()" />
      <button (click)="load()">Filtern</button>
    </div>
    @if (error()) {
      <div class="error">{{ error() }}</div>
    }
    <table class="data">
      <thead>
        <tr><th>Zeitpunkt</th><th>Aktion</th><th>Objekt</th><th>Auslöser</th><th>Vorher</th><th>Nachher</th><th>Begründung</th></tr>
      </thead>
      <tbody>
        @for (e of entries(); track e.id) {
          <tr>
            <td>{{ e.at | date: 'dd.MM.yyyy HH:mm:ss' }}</td>
            <td>{{ e.action }}</td>
            <td>{{ e.objectType }} {{ e.objectId }}</td>
            <td>{{ e.actor }}</td>
            <td><pre class="json">{{ pretty(e.before) }}</pre></td>
            <td><pre class="json">{{ pretty(e.after) }}</pre></td>
            <td>{{ e.reason }}</td>
          </tr>
        } @empty {
          <tr><td colspan="7" class="muted">Keine Einträge.</td></tr>
        }
      </tbody>
    </table>
  `,
})
export class Protokoll {
  private readonly audit = inject(AuditService);
  protected readonly entries = signal<AuditEntry[]>([]);
  protected readonly error = signal<string | null>(null);
  protected objectType = '';
  protected objectId = '';
  protected action = '';
  protected readonly pretty = prettyJson;

  constructor() {
    const params = inject(ActivatedRoute).snapshot.queryParamMap;
    this.objectType = params.get('objectType') ?? '';
    this.objectId = params.get('objectId') ?? '';
    this.load();
  }

  load(): void {
    this.audit
      .listAuditEntries({
        objectType: this.objectType || undefined,
        objectId: this.objectId || undefined,
        action: this.action || undefined,
        limit: 500,
      })
      .subscribe({
        next: (e) => {
          this.entries.set(e);
          this.error.set(null);
        },
        error: () => this.error.set('Protokoll konnte nicht geladen werden.'),
      });
  }
}
