import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { IngredientsService } from '../api/api/ingredients.service';
import { PricesService } from '../api/api/prices.service';
import { SuppliersService } from '../api/api/suppliers.service';
import { IngredientView } from '../api/model/ingredientView';
import { IngredientPrices } from '../api/model/ingredientPrices';
import { AliasView } from '../api/model/aliasView';
import { SupplierView } from '../api/model/supplierView';
import { BASE_UNIT_LABEL } from '../shared/units';
import { PriceChart, ChartPoint } from '../shared/price-chart';
import { errorMessage } from '../shared/errors';

/** Zutat mit Kalkulationspreis, Preis je Supplier, Preisverlauf und Aliasen (FR-PRC-5/6, FR-UI-11). */
@Component({
  selector: 'app-zutat-detail',
  imports: [DatePipe, DecimalPipe, RouterLink, PriceChart],
  template: `
    <p><a routerLink="/zutaten">← Zutaten</a></p>
    @if (ingredient(); as i) {
      <h1>{{ i.name }} <span class="muted">({{ unit() }})</span></h1>
      @if (error()) { <div class="error">{{ error() }}</div> }
      <div class="tiles">
        <div class="card tile">
          <span class="muted">Kalkulationspreis</span>
          @if (prices()?.calculation; as c) {
            <strong>{{ c.price | number: '1.2-4' }} €/{{ unit() }}</strong>
            <span class="muted">
              @if (c.stale) { veraltet – letzter Einkauf {{ c.lastPriceDate | date: 'dd.MM.yyyy' }} }
              @else { Ø der letzten {{ c.windowDays }} Tage }
            </span>
          } @else { <strong>–</strong><span class="muted">noch kein Einkauf</span> }
        </div>
        <div class="card tile">
          <span class="muted">Letzter Preis</span>
          <strong>{{ (prices()?.calculation?.lastPrice | number: '1.2-4') ?? '–' }} €/{{ unit() }}</strong>
          <span class="muted">{{ prices()?.calculation?.lastPriceDate | date: 'dd.MM.yyyy' }}</span>
        </div>
        <div class="card tile">
          <span class="muted">Veränderung zum Vorzeitraum</span>
          @if (prices()?.calculation?.changePercent != null) {
            <strong>{{ prices()!.calculation!.changePercent > 0 ? '+' : '' }}{{ prices()!.calculation!.changePercent | number: '1.1-1' }} %</strong>
          } @else { <strong>–</strong> }
          <span class="muted">gegenüber den {{ prices()?.calculation?.windowDays ?? 90 }} Tagen davor</span>
        </div>
      </div>

      <div class="card">
        <h2>Preisverlauf</h2>
        <app-price-chart [points]="chart()" [unit]="unit()" />
      </div>

      <div class="cols">
        <div class="card">
          <h2>Preis je Supplier</h2>
          <table class="data">
            <thead><tr><th>Supplier</th><th class="num">Letzter Preis</th><th>am</th><th class="num">Ø Zeitraum</th></tr></thead>
            <tbody>
              @for (s of prices()?.bySupplier ?? []; track s.supplierId; let first = $first) {
                <tr><td>{{ supplierName(s.supplierId) }} @if (first) { <span class="muted">günstigster</span> }</td>
                  <td class="num">{{ s.lastPrice | number: '1.2-4' }} €</td><td>{{ s.lastDate | date: 'dd.MM.yyyy' }}</td>
                  <td class="num">{{ (s.windowAverage | number: '1.2-4') ?? '–' }}</td></tr>
              } @empty { <tr><td colspan="4" class="muted">Keine Einkäufe.</td></tr> }
            </tbody>
          </table>
        </div>
        <div class="card">
          <h2>Aliase</h2>
          <table class="data">
            <thead><tr><th>Supplier</th><th>Artikel</th><th>Gebinde</th><th></th></tr></thead>
            <tbody>
              @for (a of aliases(); track a.id) {
                <tr><td>{{ supplierName(a.supplierId) }}</td><td>{{ a.articleNumber ? a.articleNumber + ' · ' : '' }}{{ a.description }}</td>
                  <td>@if (a.packageDefinition; as p) { {{ p.count | number: '1.0-3' }} × {{ p.content | number: '1.0-3' }} {{ p.unit === 'PIECE' ? 'Stk' : p.unit.toLowerCase() }} }</td>
                  <td><button class="small danger" (click)="deleteAlias(a)">Löschen</button></td></tr>
              } @empty { <tr><td colspan="4" class="muted">Aliase entstehen bei der Freigabe von Belegen.</td></tr> }
            </tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h2>Einkäufe</h2>
        <table class="data">
          <thead><tr><th>Datum</th><th>Supplier</th><th class="num">Grundmenge</th><th class="num">Effektiver Betrag</th><th class="num">€/{{ unit() }}</th><th>Beleg</th></tr></thead>
          <tbody>
            @for (p of prices()?.history ?? []; track p.id) {
              <tr [class.superseded]="p.superseded">
                <td>{{ p.priceDate | date: 'dd.MM.yyyy' }}</td><td>{{ supplierName(p.supplierId) }}</td>
                <td class="num">{{ p.baseQuantity | number: '1.0-3' }}</td><td class="num">{{ p.effectiveAmount | number: '1.2-2' }} €</td>
                <td class="num">{{ (p.normalizedPrice | number: '1.2-4') ?? 'Preisnachlass' }}</td>
                <td><a [routerLink]="['/belege', p.documentId]">Beleg {{ p.documentId }}</a> @if (p.superseded) { <span class="muted">ersetzt</span> }</td>
              </tr>
            } @empty { <tr><td colspan="6" class="muted">Noch keine Einkäufe.</td></tr> }
          </tbody>
        </table>
      </div>
      <p><a [routerLink]="['/protokoll']" [queryParams]="{ objectType: 'Ingredient', objectId: i.id }">Verlauf der Stammdaten</a></p>
    }
  `,
  styles: `
    .tiles { display: grid; grid-template-columns: repeat(3, 1fr); gap: 14px; }
    .tile { display: flex; flex-direction: column; gap: 2px; } .tile strong { font-size: 22px; font-weight: 600; }
    .cols { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
    tr.superseded td { text-decoration: line-through; color: var(--mute); }
    button.small { padding: 2px 8px; font-size: 12px; }
  `,
})
export class ZutatDetail {
  private readonly ingredientsApi = inject(IngredientsService);
  private readonly pricesApi = inject(PricesService);
  private readonly suppliersApi = inject(SuppliersService);
  readonly id = input.required<string>();
  protected readonly ingredient = signal<IngredientView | null>(null);
  protected readonly prices = signal<IngredientPrices | null>(null);
  protected readonly aliases = signal<AliasView[]>([]);
  protected readonly suppliers = signal<SupplierView[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly unit = computed(() => BASE_UNIT_LABEL[this.ingredient()?.baseUnit ?? 'KG']);
  protected readonly chart = computed<ChartPoint[]>(() =>
    (this.prices()?.history ?? [])
      .filter((p) => p.normalizedPrice != null && !p.superseded && p.baseQuantity > 0)
      .map((p) => ({ date: p.priceDate, value: p.normalizedPrice!, label: this.supplierName(p.supplierId) })),
  );

  constructor() {
    this.suppliersApi.listSuppliers({}).subscribe((s) => this.suppliers.set(s));
    effect(() => {
      const id = Number(this.id());
      this.ingredientsApi.getIngredient({ id }).subscribe((i) => this.ingredient.set(i));
      this.pricesApi.getIngredientPrices({ ingredientId: id }).subscribe((p) => this.prices.set(p));
      this.ingredientsApi.listAliases({ id }).subscribe((a) => this.aliases.set(a));
    });
  }

  supplierName(id: number): string {
    return this.suppliers().find((s) => s.id === id)?.name ?? `Supplier ${id}`;
  }

  deleteAlias(a: AliasView): void {
    if (!confirm(`Alias „${a.description}“ löschen? Künftige Belege werden dann wieder neu zugeordnet.`)) {
      return;
    }
    this.ingredientsApi.deleteAlias({ aliasId: a.id }).subscribe({
      next: () => this.aliases.set(this.aliases().filter((x) => x.id !== a.id)),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
