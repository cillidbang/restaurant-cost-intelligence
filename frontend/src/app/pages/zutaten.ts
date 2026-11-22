import { Component, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { IngredientsService } from '../api/api/ingredients.service';
import { PricesService } from '../api/api/prices.service';
import { CalculationPrice } from '../api/model/calculationPrice';
import { IngredientView } from '../api/model/ingredientView';
import { IngredientInput } from '../api/model/ingredientInput';
import { errorMessage } from '../shared/errors';
import { BASE_UNIT_LABEL, parseDecimal } from '../shared/units';

interface Form {
  id: number | null;
  name: string;
  baseUnit: IngredientInput.BaseUnitEnum;
  density: string;
  pieceWeight: string;
}

const EMPTY: Form = { id: null, name: '', baseUnit: 'KG', density: '', pieceWeight: '' };

/** Zutaten mit Basiseinheit und Umrechnungsregel pflegen (FR-UI-11). */
@Component({
  selector: 'app-zutaten',
  imports: [FormsModule, DecimalPipe, RouterLink],
  template: `
    <h1>Zutaten</h1>
    <div class="cols">
      <div>
        <div class="toolbar">
          <input placeholder="Suchen" [(ngModel)]="q" (keyup)="load()" />
          <button (click)="edit(null)">Neue Zutat</button>
        </div>
        <table class="data">
          <thead><tr><th>Name</th><th>Basiseinheit</th><th class="num">Kalkulationspreis</th><th class="num">Veränderung</th><th>Umrechnungsregel</th><th></th></tr></thead>
          <tbody>
            @for (i of items(); track i.id) {
              <tr [class.selected]="form().id === i.id">
                <td><a [routerLink]="['/zutaten', i.id]">{{ i.name }}</a></td>
                <td>{{ unit[i.baseUnit] }} @if (i.baseUnitLocked) { <span class="muted" title="Es gibt Preise">🔒</span> }</td>
                <td class="num">
                  @if (calc()[i.id]; as c) {
                    {{ c.price | number: '1.2-4' }} €/{{ unit[i.baseUnit] }}
                    @if (c.stale) { <span class="stale" title="Kein Einkauf im Betrachtungszeitraum">veraltet</span> }
                  } @else { <span class="muted">–</span> }
                </td>
                <td class="num">
                  @if (calc()[i.id]?.changePercent != null) {
                    <span [class.up]="calc()[i.id]!.changePercent > 0">{{ calc()[i.id]!.changePercent > 0 ? '+' : '' }}{{ calc()[i.id]!.changePercent | number: '1.1-1' }} %</span>
                  }
                </td>
                <td class="muted">
                  @if (i.densityKgPerL) { Dichte {{ i.densityKgPerL | number: '1.0-4' }} kg/l }
                  @if (i.pieceWeightKg) { Stückgewicht {{ i.pieceWeightKg * 1000 | number: '1.0-1' }} g }
                </td>
                <td><a (click)="edit(i)" href="javascript:void(0)">Bearbeiten</a></td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="muted">Noch keine Zutaten.</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (open()) {
        <form class="card" (ngSubmit)="save()">
          <h2>{{ form().id ? 'Zutat bearbeiten' : 'Neue Zutat' }}</h2>
          <label>Name <input name="name" [(ngModel)]="form().name" required /></label>
          <label>Basiseinheit
            <select name="baseUnit" [(ngModel)]="form().baseUnit" [disabled]="locked()">
              <option value="KG">kg</option><option value="L">l</option><option value="PIECE">Stück</option>
            </select>
          </label>
          @if (locked()) { <p class="muted">Basiseinheit ist fest, weil es bereits Preise gibt.</p> }
          <fieldset>
            <legend>Umrechnungsregel (optional)</legend>
            <label>Dichte in kg/l <input name="density" [(ngModel)]="form().density" placeholder="z. B. 0,92" /></label>
            <label>Stückgewicht in kg <input name="pieceWeight" [(ngModel)]="form().pieceWeight" placeholder="z. B. 0,06" /></label>
          </fieldset>
          @if (error()) { <div class="error">{{ error() }}</div> }
          <div class="toolbar">
            <button class="primary" type="submit">Speichern</button>
            <button type="button" (click)="open.set(false)">Abbrechen</button>
            @if (form().id) { <button type="button" class="danger" (click)="remove()">Löschen</button> }
          </div>
        </form>
      }
    </div>
  `,
  styles: `
    .cols { display: grid; grid-template-columns: 1fr 340px; gap: 20px; align-items: start; }
    form label { display: block; margin-bottom: 10px; } form input, form select { width: 100%; }
    fieldset { border: 1px solid var(--line); border-radius: 6px; margin: 0 0 10px; }
    tr.selected td { background: var(--accent-bg); }
    .stale { font-size: 11px; color: var(--yellow); margin-left: 4px; }
    .up { color: var(--red); }
  `,
})
export class Zutaten {
  private readonly api = inject(IngredientsService);
  private readonly pricesApi = inject(PricesService);
  protected readonly calc = signal<Record<number, CalculationPrice>>({});
  protected readonly items = signal<IngredientView[]>([]);
  protected readonly form = signal<Form>({ ...EMPTY });
  protected readonly open = signal(false);
  protected readonly locked = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly unit = BASE_UNIT_LABEL;
  protected q = '';

  constructor() {
    this.load();
  }

  load(): void {
    this.api.listIngredients({ q: this.q || undefined }).subscribe((i) => {
      this.items.set(i);
      if (i.length) {
        this.pricesApi.listCalculationPrices({ ingredientIds: i.map((x) => x.id) }).subscribe((c) => {
          const map: Record<number, CalculationPrice> = {};
          c.forEach((x) => (map[x.ingredientId] = x));
          this.calc.set(map);
        });
      }
    });
  }

  edit(i: IngredientView | null): void {
    this.error.set(null);
    this.locked.set(i?.baseUnitLocked ?? false);
    this.form.set(
      i
        ? {
            id: i.id,
            name: i.name,
            baseUnit: i.baseUnit,
            density: i.densityKgPerL?.toString().replace('.', ',') ?? '',
            pieceWeight: i.pieceWeightKg?.toString().replace('.', ',') ?? '',
          }
        : { ...EMPTY },
    );
    this.open.set(true);
  }

  save(): void {
    const f = this.form();
    const input: IngredientInput = {
      name: f.name,
      baseUnit: f.baseUnit,
      densityKgPerL: parseDecimal(f.density) ?? undefined,
      pieceWeightKg: parseDecimal(f.pieceWeight) ?? undefined,
    };
    const call = f.id
      ? this.api.updateIngredient({ id: f.id, ingredientInput: input })
      : this.api.createIngredient({ ingredientInput: input });
    call.subscribe({
      next: () => {
        this.open.set(false);
        this.load();
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  remove(): void {
    const id = this.form().id;
    if (!id || !confirm(`„${this.form().name}“ löschen?`)) {
      return;
    }
    this.api.deleteIngredient({ id }).subscribe({
      next: () => {
        this.open.set(false);
        this.load();
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
