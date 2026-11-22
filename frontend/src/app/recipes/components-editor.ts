import { Component, input, model } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { IngredientView } from '../api/model/ingredientView';
import { RecipeView } from '../api/model/recipeView';
import { BASE_UNIT_LABEL } from '../shared/units';

/** Bearbeitbare Zeile eines Rezepts (Zahlen als Text mit deutschem Komma). */
export interface ComponentRow {
  type: 'ingredient' | 'recipe';
  refId: number | null;
  quantity: string;
  unit: 'G' | 'KG' | 'ML' | 'L' | 'PIECE' | 'PORTION';
  usable: string;
}

export const UNIT_LABEL: Record<string, string> = { G: 'g', KG: 'kg', ML: 'ml', L: 'l', PIECE: 'Stück', PORTION: 'Portion' };

/** Bestandteile eines Rezepts: Zutat oder Grundrezept, Menge, Einheit, Verwertbarkeit (FR-RCP-1). */
@Component({
  selector: 'app-components-editor',
  imports: [FormsModule],
  template: `
    <table class="data comp">
      <thead><tr><th>Art</th><th>Zutat / Grundrezept</th><th class="num">Menge</th><th>Einheit</th><th class="num" title="Anteil nach Putz-, Schäl-, Abtropf- oder Zapfverlust">Verwertbar %</th><th></th></tr></thead>
      <tbody>
        @for (r of rows(); track $index; let i = $index) {
          <tr>
            <td>
              <select [ngModel]="r.type" (ngModelChange)="set(i, { type: $event, refId: null })" [name]="'t' + i">
                <option value="ingredient">Zutat</option><option value="recipe">Grundrezept</option>
              </select>
            </td>
            <td>
              <select [ngModel]="r.refId" (ngModelChange)="set(i, { refId: $event })" [name]="'r' + i">
                <option [ngValue]="null">– wählen –</option>
                @if (r.type === 'ingredient') {
                  @for (x of ingredients(); track x.id) { <option [ngValue]="x.id">{{ x.name }} ({{ base[x.baseUnit] }})</option> }
                } @else {
                  @for (x of baseRecipes(); track x.id) { <option [ngValue]="x.id">{{ x.name }} (Ausbeute {{ x.yieldQuantity }} {{ units[x.yieldUnit] }})</option> }
                }
              </select>
            </td>
            <td><input class="num q" [ngModel]="r.quantity" (ngModelChange)="set(i, { quantity: $event })" [name]="'q' + i" /></td>
            <td>
              <select [ngModel]="r.unit" (ngModelChange)="set(i, { unit: $event })" [name]="'u' + i">
                @for (u of unitKeys; track u) { <option [value]="u">{{ units[u] }}</option> }
              </select>
            </td>
            <td><input class="num p" [ngModel]="r.usable" (ngModelChange)="set(i, { usable: $event })" [name]="'p' + i" placeholder="100" /></td>
            <td><button type="button" class="small danger" (click)="remove(i)" title="Bestandteil entfernen">✕</button></td>
          </tr>
        }
      </tbody>
    </table>
    <button type="button" class="small" (click)="add()">+ Bestandteil</button>
  `,
  styles: `
    .comp select { max-width: 240px; } .q { width: 80px; } .p { width: 60px; }
    button.small { padding: 2px 8px; font-size: 12px; margin-top: 6px; }
  `,
})
export class ComponentsEditor {
  readonly rows = model.required<ComponentRow[]>();
  readonly ingredients = input<IngredientView[]>([]);
  readonly baseRecipes = input<RecipeView[]>([]);
  protected readonly units = UNIT_LABEL;
  protected readonly unitKeys = Object.keys(UNIT_LABEL) as ComponentRow['unit'][];
  protected readonly base = BASE_UNIT_LABEL;

  set(i: number, patch: Partial<ComponentRow>): void {
    this.rows.update((rows) => rows.map((r, j) => (j === i ? { ...r, ...patch } : r)));
  }

  add(): void {
    this.rows.update((rows) => [...rows, { type: 'ingredient', refId: null, quantity: '', unit: 'G', usable: '' }]);
  }

  remove(i: number): void {
    this.rows.update((rows) => rows.filter((_, j) => j !== i));
  }
}
