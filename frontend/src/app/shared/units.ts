export const BASE_UNIT_LABEL: Record<string, string> = { KG: 'kg', L: 'l', PIECE: 'Stück' };

/** Zahl aus einem Eingabefeld mit deutschem Dezimalkomma; leer → null. */
export function parseDecimal(value: string | number | null | undefined): number | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const n = typeof value === 'number' ? value : Number(String(value).replace(/\s/g, '').replace(',', '.'));
  return Number.isFinite(n) ? n : null;
}
