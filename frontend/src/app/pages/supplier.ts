import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { SuppliersService } from '../api/api/suppliers.service';
import { SupplierView } from '../api/model/supplierView';
import { SupplierInput } from '../api/model/supplierInput';
import { errorMessage } from '../shared/errors';

interface Form {
  id: number | null;
  name: string;
  vatId: string;
  taxNumber: string;
  ibans: string;
  address: string;
}

const EMPTY: Form = { id: null, name: '', vatId: '', taxNumber: '', ibans: '', address: '' };

/** Supplier-Stammdaten pflegen und zusammenführen (FR-UI-12). */
@Component({
  selector: 'app-supplier',
  imports: [FormsModule, RouterLink],
  template: `
    <h1>Supplier</h1>
    <div class="cols">
      <div>
        <div class="toolbar">
          <input placeholder="Suchen" [(ngModel)]="q" (keyup)="load()" />
          <button (click)="edit(null)">Neuer Supplier</button>
        </div>
        <table class="data">
          <thead><tr><th>Name</th><th>USt-IdNr.</th><th>IBAN</th><th></th></tr></thead>
          <tbody>
            @for (s of items(); track s.id) {
              <tr [class.selected]="form().id === s.id">
                <td><a (click)="edit(s)" href="javascript:void(0)">{{ s.name }}</a></td>
                <td>{{ s.vatId }}</td>
                <td class="muted">{{ s.ibans.join(', ') }}</td>
                <td>
                  <a [routerLink]="['/belege']" [queryParams]="{ q: s.name }">Belege</a> ·
                  <a [routerLink]="['/protokoll']" [queryParams]="{ objectType: 'Supplier', objectId: s.id }">Verlauf</a>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="4" class="muted">Noch keine Supplier. Sie entstehen auch automatisch bei der Belegprüfung.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (open()) {
        <div>
          <form class="card" (ngSubmit)="save()">
            <h2>{{ form().id ? 'Supplier bearbeiten' : 'Neuer Supplier' }}</h2>
            <label>Name <input name="name" [(ngModel)]="form().name" required /></label>
            <label>USt-IdNr. <input name="vatId" [(ngModel)]="form().vatId" /></label>
            <label>Steuernummer <input name="taxNumber" [(ngModel)]="form().taxNumber" /></label>
            <label>IBANs (eine je Zeile) <textarea name="ibans" rows="3" [(ngModel)]="form().ibans"></textarea></label>
            <label>Adresse <textarea name="address" rows="2" [(ngModel)]="form().address"></textarea></label>
            @if (error()) { <div class="error">{{ error() }}</div> }
            <div class="toolbar">
              <button class="primary" type="submit">Speichern</button>
              <button type="button" (click)="open.set(false)">Abbrechen</button>
            </div>
          </form>
          @if (form().id) {
            <div class="card">
              <h2>Zusammenführen</h2>
              <p class="muted">Dieser Supplier geht im gewählten auf. Belege, Aliase und Preise wandern mit, dieser Eintrag wird gelöscht.</p>
              <select [(ngModel)]="mergeTarget">
                <option [ngValue]="null">– Ziel wählen –</option>
                @for (s of items(); track s.id) {
                  @if (s.id !== form().id) { <option [ngValue]="s.id">{{ s.name }}</option> }
                }
              </select>
              <button class="danger" [disabled]="!mergeTarget" (click)="merge()">Zusammenführen</button>
            </div>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .cols { display: grid; grid-template-columns: 1fr 360px; gap: 20px; align-items: start; }
    form label { display: block; margin-bottom: 10px; } form input, form textarea { width: 100%; }
    tr.selected td { background: var(--accent-bg); }
  `,
})
export class Supplier {
  private readonly api = inject(SuppliersService);
  protected readonly items = signal<SupplierView[]>([]);
  protected readonly form = signal<Form>({ ...EMPTY });
  protected readonly open = signal(false);
  protected readonly error = signal<string | null>(null);
  protected q = '';
  protected mergeTarget: number | null = null;

  constructor() {
    this.load();
  }

  load(): void {
    this.api.listSuppliers({ q: this.q || undefined }).subscribe((s) => this.items.set(s));
  }

  edit(s: SupplierView | null): void {
    this.error.set(null);
    this.mergeTarget = null;
    this.form.set(
      s
        ? { id: s.id, name: s.name, vatId: s.vatId ?? '', taxNumber: s.taxNumber ?? '', ibans: s.ibans.join('\n'), address: s.address ?? '' }
        : { ...EMPTY },
    );
    this.open.set(true);
  }

  save(): void {
    const f = this.form();
    const input: SupplierInput = {
      name: f.name,
      vatId: f.vatId || undefined,
      taxNumber: f.taxNumber || undefined,
      ibans: f.ibans.split(/\n|,/).map((s) => s.trim()).filter(Boolean),
      address: f.address || undefined,
    };
    const call = f.id
      ? this.api.updateSupplier({ id: f.id, supplierInput: input })
      : this.api.createSupplier({ supplierInput: input });
    call.subscribe({
      next: () => {
        this.open.set(false);
        this.load();
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  merge(): void {
    const id = this.form().id;
    const target = this.items().find((s) => s.id === this.mergeTarget);
    if (!id || !target || !confirm(`„${this.form().name}“ in „${target.name}“ zusammenführen? Das lässt sich nicht rückgängig machen.`)) {
      return;
    }
    this.api.mergeSupplier({ id, targetId: target.id }).subscribe({
      next: () => {
        this.open.set(false);
        this.load();
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
