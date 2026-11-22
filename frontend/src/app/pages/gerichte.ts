import { Component, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RecipesService } from '../api/api/recipes.service';
import { IngredientsService } from '../api/api/ingredients.service';
import { DishView } from '../api/model/dishView';
import { DishInput } from '../api/model/dishInput';
import { RecipeView } from '../api/model/recipeView';
import { IngredientView } from '../api/model/ingredientView';
import { ComponentRow, ComponentsEditor } from '../recipes/components-editor';
import { CostTable } from '../recipes/cost-table';
import { toComponents, toRows } from '../recipes/convert';
import { errorMessage } from '../shared/errors';
import { parseDecimal } from '../shared/units';

/** Gerichte mit Wareneinsatzquote, Deckungsbeitrag I und Preisschwellen (FR-UI-14). */
@Component({
  selector: 'app-gerichte',
  imports: [FormsModule, DecimalPipe, ComponentsEditor, CostTable],
  template: `
    <h1>Gerichte</h1>
    <div class="cols">
      <div>
        <div class="toolbar"><button (click)="edit(null)">Neues Gericht</button></div>
        <table class="data">
          <thead><tr><th>Gericht</th><th class="num">Brutto</th><th class="num">Rezeptkosten</th><th class="num">Wareneinsatz</th><th class="num">DB I</th></tr></thead>
          <tbody>
            @for (d of dishes(); track d.id) {
              <tr [class.selected]="current()?.id === d.id">
                <td><a (click)="edit(d)" href="javascript:void(0)">{{ d.name }}</a> <span class="muted">{{ d.category === 'DRINK' ? 'Getränk' : 'Speise' }}</span></td>
                <td class="num">{{ d.grossPrice | number: '1.2-2' }} €</td>
                <td class="num">{{ d.cost.total | number: '1.2-2' }} € @if (!d.cost.complete) { <span class="warn" title="Preise fehlen">unvollständig</span> }</td>
                <td class="num">
                  <span class="ratio" [class.over]="d.overTarget">{{ d.costRatio * 100 | number: '1.1-1' }} %</span>
                  @if (d.overTarget) { <span class="over-label">über Ziel {{ d.targetCostRatio * 100 | number: '1.0-1' }} %</span> }
                </td>
                <td class="num">{{ d.contributionMargin | number: '1.2-2' }} €</td>
              </tr>
            } @empty { <tr><td colspan="5" class="muted">Noch keine Gerichte.</td></tr> }
          </tbody>
        </table>
      </div>
      @if (open()) {
        <div>
          <form class="card" (ngSubmit)="save()">
            <h2>{{ current() ? 'Gericht bearbeiten' : 'Neues Gericht' }} @if (current()) { <span class="muted">Rezept Version {{ current()!.recipeVersion }}</span> }</h2>
            <label>Name <input name="name" [(ngModel)]="name" required /></label>
            <div class="row">
              <label>Art
                <select name="cat" [(ngModel)]="category" (ngModelChange)="vatRate = $event === 'DRINK' ? '19' : '7'">
                  <option value="FOOD">Speise</option><option value="DRINK">Getränk</option>
                </select>
              </label>
              <label>Verkaufspreis brutto € <input class="num" name="gross" [(ngModel)]="grossPrice" /></label>
              <label>MwSt % <input class="num" name="vat" [(ngModel)]="vatRate" /></label>
              <label>Ziel-Wareneinsatz % <input class="num" name="target" [(ngModel)]="target" placeholder="Standard" /></label>
            </div>
            <p class="muted">Rezept für 1 Portion:</p>
            <app-components-editor [(rows)]="rows" [ingredients]="ingredients()" [baseRecipes]="baseRecipes()" />
            @if (error()) { <div class="error">{{ error() }}</div> }
            <div class="toolbar">
              <button class="primary" type="submit">Speichern</button>
              <button type="button" (click)="open.set(false)">Schließen</button>
              @if (current()) { <button type="button" class="danger" (click)="remove()">Löschen</button> }
            </div>
          </form>
          @if (current(); as d) {
            <div class="card kpis">
              <div><span class="muted">Netto</span><strong>{{ d.netPrice | number: '1.2-2' }} €</strong></div>
              <div><span class="muted">Rezeptkosten</span><strong>{{ d.cost.total | number: '1.2-2' }} €</strong></div>
              <div><span class="muted">Wareneinsatzquote</span><strong [class.over]="d.overTarget">{{ d.costRatio * 100 | number: '1.1-1' }} %</strong>
                <span class="muted">Ziel {{ d.targetCostRatio * 100 | number: '1.0-1' }} %{{ d.targetOverridden ? ' (eigenes)' : '' }}</span></div>
              <div><span class="muted">Deckungsbeitrag I</span><strong>{{ d.contributionMargin | number: '1.2-2' }} €</strong></div>
            </div>
            <div class="card"><h2>Kosten je Bestandteil</h2><app-cost-table [cost]="d.cost" /></div>
            <div class="card">
              <h2>Was darf eine Zutat kosten?</h2>
              <p class="muted">Ab diesem Kalkulationspreis verfehlt das Gericht die Ziel-Wareneinsatzquote (bei sonst gleichen Preisen).</p>
              <table class="data">
                <thead><tr><th>Zutat</th><th class="num">Menge je Portion</th><th class="num">Aktuell</th><th class="num">Ziel verfehlt ab</th></tr></thead>
                <tbody>
                  @for (t of d.thresholds; track t.ingredientId) {
                    <tr>
                      <td>{{ t.ingredientName }}</td>
                      <td class="num">{{ t.quantityPerPortion | number: '1.0-4' }} {{ t.unit }}</td>
                      <td class="num">{{ t.currentPrice | number: '1.2-4' }} €/{{ t.unit }}</td>
                      <td class="num">@if (t.maxPrice > 0) { {{ t.maxPrice | number: '1.2-4' }} €/{{ t.unit }} } @else { <span class="over">schon verfehlt</span> }</td>
                    </tr>
                  } @empty { <tr><td colspan="4" class="muted">Keine Zutaten mit Preis.</td></tr> }
                </tbody>
              </table>
            </div>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .cols { display: grid; grid-template-columns: 1fr 1.2fr; gap: 20px; align-items: start; }
    form label { display: block; margin-bottom: 10px; } form > label input { width: 100%; }
    .row { display: flex; gap: 12px; flex-wrap: wrap; } .row input { width: 110px; }
    tr.selected td { background: var(--accent-bg); }
    .warn { color: var(--yellow); font-size: 11px; display: block; }
    .over { color: var(--red); font-weight: 600; } .over-label { display: block; font-size: 11px; color: var(--red); }
    .kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 10px; }
    .kpis div { display: flex; flex-direction: column; } .kpis strong { font-size: 20px; font-weight: 600; }
  `,
})
export class Gerichte {
  private readonly api = inject(RecipesService);
  private readonly ingredientApi = inject(IngredientsService);
  protected readonly dishes = signal<DishView[]>([]);
  protected readonly baseRecipes = signal<RecipeView[]>([]);
  protected readonly ingredients = signal<IngredientView[]>([]);
  protected readonly current = signal<DishView | null>(null);
  protected readonly open = signal(false);
  protected readonly error = signal<string | null>(null);
  protected rows = signal<ComponentRow[]>([]);
  protected name = '';
  protected category: DishInput['category'] = 'FOOD';
  protected grossPrice = '';
  protected vatRate = '7';
  protected target = '';

  constructor() {
    this.load();
    this.ingredientApi.listIngredients({}).subscribe((i) => this.ingredients.set(i));
    this.api.listRecipes().subscribe((r) => this.baseRecipes.set(r.filter((x) => !x.dishId)));
  }

  load(): void {
    this.api.listDishes().subscribe((d) => this.dishes.set(d));
  }

  edit(d: DishView | null): void {
    this.error.set(null);
    this.current.set(d);
    this.name = d?.name ?? '';
    this.category = d?.category ?? 'FOOD';
    this.grossPrice = d ? String(d.grossPrice).replace('.', ',') : '';
    this.vatRate = d ? String(d.vatRate).replace('.', ',') : '7';
    this.target = d?.targetOverridden ? String(Math.round(d.targetCostRatio * 1000) / 10).replace('.', ',') : '';
    this.rows.set(d ? toRows(d.components) : [{ type: 'ingredient', refId: null, quantity: '', unit: 'G', usable: '' }]);
    this.open.set(true);
  }

  save(): void {
    const target = parseDecimal(this.target);
    const input: DishInput = {
      name: this.name,
      category: this.category,
      grossPrice: parseDecimal(this.grossPrice) ?? 0,
      vatRate: parseDecimal(this.vatRate) ?? undefined,
      targetCostRatio: target != null ? target / 100 : undefined,
      components: toComponents(this.rows()),
    };
    const id = this.current()?.id;
    (id ? this.api.updateDish({ id, dishInput: input }) : this.api.createDish({ dishInput: input })).subscribe({
      next: (d) => {
        this.load();
        this.edit(d);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  remove(): void {
    const d = this.current();
    if (d && confirm(`Gericht „${d.name}“ löschen?`)) {
      this.api.deleteDish({ id: d.id }).subscribe({
        next: () => {
          this.open.set(false);
          this.load();
        },
        error: (e) => this.error.set(errorMessage(e)),
      });
    }
  }
}
