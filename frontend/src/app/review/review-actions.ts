import { Finding } from '../api/model/finding';
import { ReviewLine as ReviewViewLine } from '../api/model/reviewLine';

/** Aktion zu einem Befund; `kind` wird von der Prüfansicht ausgeführt. */
export interface FindingAction {
  label: string;
  kind: 'ack' | 'fixTotal' | 'confirmAssignment' | 'confirmDiscount' | 'unlinkDiscount' | 'adoptIban' | 'notDuplicate' | 'discard' | 'createSupplier';
  primary?: boolean;
}

export const isOpen = (f: Finding) => f.severity !== 'INFO' && !f.acknowledged;

/** Welche Aktionen zu welchem Befund passen (Spezifikation § 6.4, Spalte „Lösung“). */
export function actionsFor(f: Finding, line?: ReviewViewLine): FindingAction[] {
  if (f.acknowledged) {
    return [];
  }
  switch (f.code) {
    case 'LINE_TOTAL_MISMATCH': {
      const fix: FindingAction[] = line?.quantity != null && line.netUnitPrice != null
        ? [{ label: `Betrag auf ${fmt(round2(line.quantity * line.netUnitPrice))} korrigieren`, kind: 'fixTotal' }]
        : [];
      return [{ label: `Gedruckter Betrag gilt (${fmt(line?.netTotalPrice ?? line?.grossTotalPrice)})`, kind: 'ack', primary: true }, ...fix];
    }
    case 'PRICE_OUTLIER':
      return [{ label: 'Preis stimmt', kind: 'ack', primary: true }];
    case 'LLM_PROPOSAL':
      return [{ label: 'Zuordnung übernehmen', kind: 'confirmAssignment', primary: true }];
    case 'DISCOUNT_LINK_PROPOSED':
      return [
        { label: 'Verknüpfung bestätigen', kind: 'confirmDiscount', primary: true },
        { label: 'Als Rechnungsrabatt behandeln', kind: 'unlinkDiscount' },
      ];
    case 'IBAN_CHANGED':
      return [
        { label: 'IBAN übernehmen', kind: 'adoptIban', primary: true },
        { label: 'Gesehen', kind: 'ack' },
      ];
    case 'DUPLICATE_INVOICE_NUMBER':
      return [
        { label: 'Beleg verwerfen', kind: 'discard', primary: true },
        { label: 'Keine Dublette', kind: 'notDuplicate' },
      ];
    case 'NEW_SUPPLIER':
      return [{ label: 'Supplier anlegen', kind: 'createSupplier', primary: true }];
    case 'TAX_ROUNDING_DEVIATION':
    case 'SOURCE_NOT_VERIFIED':
    case 'PROMPT_INJECTION_TEXT':
      return [{ label: 'Gesehen', kind: 'ack', primary: true }];
    default:
      return [];
  }
}

export const SEVERITY_LABEL: Record<string, string> = { BLOCKING: 'blockierend', WARNING: 'Warnung', INFO: 'Info' };

export const KIND_LABEL: Record<string, string> = {
  GOODS: 'Ware', DEPOSIT: 'Pfand', DEPOSIT_RETURN: 'Leergut', DISCOUNT: 'Rabatt', FEE: 'Gebühr', NON_FOOD: 'Non-Food',
};

export function round2(v: number): number {
  return Math.round(v * 100) / 100;
}

export function fmt(v: number | null | undefined, digits = 2): string {
  return v == null ? '–' : v.toLocaleString('de-DE', { minimumFractionDigits: digits, maximumFractionDigits: Math.max(digits, 2) });
}

/** Zahl fürs Eingabefeld (deutsches Komma). */
export function edit(v: number | null | undefined): string {
  return v == null ? '' : String(v).replace('.', ',');
}
