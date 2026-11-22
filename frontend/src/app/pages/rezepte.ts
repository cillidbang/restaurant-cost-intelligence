import { Component, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { RecipesService } from '../api/api/recipes.service';
import { IngredientsService } from '../api/api/ingredients.service';
import { RecipeView } from '../api/model/recipeView';
import { RecipeVersionView } from '../api/model/recipeVersionView';
import { IngredientView } from '../api/model/ingredientView';
import { RecipeInput } from '../api/model/recipeInput';
import { ComponentRow, ComponentsEditor, UNIT_LABEL } from '../recipes/components-editor';
import { CostTable } from '../recipes/cost-table';
import { toComponents, toRows } from '../recipes/convert';
import { errorMessage } from '../shared/errors';
import { parseDecimal } from '../shared/units';

/** Rezepte und Grundrezepte mit Ausbeute, Versionen und Kalkulation (FR-UI-13). */
@Component({
  selector: 'app-rezepte',
  imports: [FormsModule, DecimalPipe, DatePipe, RouterLink, ComponentsEditor, CostTable],
  template: `
    <h1>Rezepte und Grundrezepte</h1>
    <div class="cols">
      <div>
        <div class="toolbar"><button (click)="edit(null)">Neues Rezept</button></div>
        <table class="data">
          <thead><tr><th>Name</th><th class="num">Ausbeute</th><th class="num">Kosten</th><th class="num">je Einheit</th><th>Verwendet in</th></tr></thead>
          <tbody>
            @for (r of recipes(); track r.id) {
              <tr [class.selected]="current()?.id === r.id">
                <td>
                  <a (click)="edit(r)" href="javascript:void(0)">{{ r.name }}</a>
                  @if (r.dishId) { <span class="muted"> · Gericht</span> }
                  @if (!r.cost.complete) { <span class="warn"> · unvollständig</span> }
                </td>
                <td class="num">{{ r.yieldQuantity | number: '1.0-3' }} {{ units[r.yieldUnit] }}</td>
                <td class="num">{{ r.cost.total | number: '1.2-2' }} €</td>
                <td class="num">{{ r.costPerYieldUnit | number: '1.2-4' }} €/{{ units[r.yieldUnit] }}</td>
                <td class="muted">{{ r.usedIn.join(', ') }}</td>
              </tr>
            } @empty { <tr><td colspan="5" class="muted">Noch keine Rezepte.</td></tr> }
          </tbody>
        </table>
      </div>
      @if (open()) {
        <div>
          <form class="card" (ngSubmit)="save()">
            <h2>{{ current() ? 'Rezept bearbeiten' : 'Neues Rezept' }} @if (current()) { <span class="muted">Version {{ current()!.version }}</span> }</h2>
            @if (current()?.dishId) {
              <p class="muted">Gehört zum Gericht – Bestandteile bitte unter <a routerLink="/gerichte">Gerichte</a> pflegen.</p>
            }
            <label>Name <input name="name" [(ngModel)]="name" required /></label>
            <div class="row">
              <label>Ausbeute <input class="num" name="yq" [(ngModel)]="yieldQuantity" [disabled]="!!current()?.dishId" /></label>
              <label>Einheit
                <select name="yu" [(ngModel)]="yieldUnit" [disabled]="!!current()?.dishId">
                  <option value="KG">kg</option><option value="L">l</option><option value="PIECE">Stück</option><option value="PORTION">Portionen</option>
                </select>
              </label>
            </div>
            <app-components-editor [(rows)]="rows" [ingredients]="ingredients()" [baseRecipes]="others()" />
            @if (error()) { <div class="error">{{ error() }}</div> }
            <div class="toolbar">
              <button class="primary" type="submit" [disabled]="!!current()?.dishId">Speichern (neue Version)</button>
              <button type="button" (click)="open.set(false)">Schließen</button>
              @if (current() && !current()!.dishId) { <button type="button" class="danger" (click)="remove()">Löschen</button> }
            </div>
          </form>
          @if (current(); as r) {
            <div class="card"><h2>Kalkulation</h2><app-cost-table [cost]="r.cost" /></div>
            <div class="card">
              <h2>Versionen</h2>
              <ul class="versions">
                @for (v of versions(); track v.number) {
                  <li>Version {{ v.number }} · gültig ab {{ v.validFrom | date: 'dd.MM.yyyy HH:mm' }} · {{ v.components.length }} Bestandteile, Ausbeute {{ v.yieldQuantity | number: '1.0-3' }} {{ units[v.yieldUnit] }}</li>
                }
              </ul>
            </div>
          }
        </div>
      }
    </div>
  `,
  styles: `
    .cols { display: grid; grid-template-columns: 1fr 1.1fr; gap: 20px; align-items: start; }
    form label { display: block; margin-bottom: 10px; } form > label input { width: 100%; }
    .row { display: flex; gap: 12px; } tr.selected td { background: var(--accent-bg); }
    .warn { color: var(--yellow); font-size: 12px; } .versions { margin: 0; padding-left: 18px; font-size: 13px; }
  `,
})
export class Rezepte {
  private readonly api = inject(RecipesService);
  private readonly ingredientApi = inject(IngredientsService);
  protected readonly recipes = signal<RecipeView[]>([]);
  protected readonly ingredients = signal<IngredientView[]>([]);
  protected readonly current = signal<RecipeView | null>(null);
  protected readonly versions = signal<RecipeVersionView[]>([]);
  protected readonly open = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly units = UNIT_LABEL;
  protected rows = signal<ComponentRow[]>([]);
  protected name = '';
  protected yieldQuantity = '1';
  protected yieldUnit: RecipeInput['yieldUnit'] = 'KG';

  constructor() {
    this.load();
    this.ingredientApi.listIngredients({}).subscribe((i) => this.ingredients.set(i));
  }

  protected others(): RecipeView[] {
    return this.recipes().filter((r) => r.id !== this.current()?.id);
  }

  load(): void {
    this.api.listRecipes().subscribe((r) => this.recipes.set(r));
  }

  edit(r: RecipeView | null): void {
    this.error.set(null);
    this.current.set(r);
    this.name = r?.name ?? '';
    this.yieldQuantity = r ? String(r.yieldQuantity).replace('.', ',') : '1';
    this.yieldUnit = r?.yieldUnit ?? 'KG';
    this.rows.set(r ? toRows(r.components) : [{ type: 'ingredient', refId: null, quantity: '', unit: 'G', usable: '' }]);
    if (r) {
      this.api.listRecipeVersions({ id: r.id }).subscribe((v) => this.versions.set(v));
    }
    this.open.set(true);
  }

  save(): void {
    const input: RecipeInput = {
      name: this.name,
      yieldQuantity: parseDecimal(this.yieldQuantity) ?? 0,
      yieldUnit: this.yieldUnit,
      components: toComponents(this.rows()),
    };
    const id = this.current()?.id;
    (id ? this.api.updateRecipe({ id, recipeInput: input }) : this.api.createRecipe({ recipeInput: input })).subscribe({
      next: (r) => {
        this.load();
        this.edit(r);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  remove(): void {
    const r = this.current();
    if (r && confirm(`Rezept „${r.name}“ löschen?`)) {
      this.api.deleteRecipe({ id: r.id }).subscribe({
        next: () => {
          this.open.set(false);
          this.load();
        },
        error: (e) => this.error.set(errorMessage(e)),
      });
    }
  }
}
