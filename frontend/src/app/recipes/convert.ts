import { ComponentInput as RecipeComponent } from '../api/model/componentInput';
import { parseDecimal } from '../shared/units';
import { ComponentRow } from './components-editor';

export function toRows(components: RecipeComponent[]): ComponentRow[] {
  return components.map((c) => ({
    type: c.baseRecipeId ? 'recipe' : 'ingredient',
    refId: c.baseRecipeId ?? c.ingredientId ?? null,
    quantity: String(c.quantity).replace('.', ','),
    unit: c.unit as ComponentRow['unit'],
    usable: c.usablePercent != null ? String(c.usablePercent).replace('.', ',') : '',
  }));
}

/** Zeilen in API-Bestandteile; unvollständige Zeilen werden ausgelassen. */
export function toComponents(rows: ComponentRow[]): RecipeComponent[] {
  return rows
    .filter((r) => r.refId != null && parseDecimal(r.quantity) != null)
    .map((r) => ({
      ingredientId: r.type === 'ingredient' ? r.refId! : undefined,
      baseRecipeId: r.type === 'recipe' ? r.refId! : undefined,
      quantity: parseDecimal(r.quantity)!,
      unit: r.unit,
      usablePercent: parseDecimal(r.usable) ?? undefined,
    }));
}
