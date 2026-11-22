import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ReviewService } from '../api/api/review.service';
import { IngredientsService } from '../api/api/ingredients.service';
import { SuppliersService } from '../api/api/suppliers.service';
import { DocumentsService } from '../api/api/documents.service';
import { ReviewView } from '../api/model/reviewView';
import { ReviewLine as ReviewViewLine } from '../api/model/reviewLine';
import { Finding } from '../api/model/finding';
import { LineInput } from '../api/model/lineInput';
import { HeaderInput } from '../api/model/headerInput';
import { IngredientView } from '../api/model/ingredientView';
import { SupplierView } from '../api/model/supplierView';
import { OriginalViewer } from '../documents/original-viewer';
import { errorMessage } from '../shared/errors';
import { parseDecimal, BASE_UNIT_LABEL } from '../shared/units';
import { FindingAction, KIND_LABEL, SEVERITY_LABEL, actionsFor, edit, fmt, isOpen, round2 } from '../review/review-actions';

interface NewIngredientForm {
  lineId: number;
  name: string;
  baseUnit: 'KG' | 'L' | 'PIECE';
}

/** Prüfansicht „Alle Positionen“ (FR-UI-5): Original links, Kopf, Befunde und editierbare Positionen rechts. */
@Component({
  selector: 'app-pruefung',
  imports: [FormsModule, RouterLink, DecimalPipe, OriginalViewer],
  templateUrl: './pruefung.html',
  styleUrl: './pruefung.css',
})
export class Pruefung {
  private readonly api = inject(ReviewService);
  private readonly ingredientApi = inject(IngredientsService);
  private readonly supplierApi = inject(SuppliersService);
  private readonly documentApi = inject(DocumentsService);
  private readonly router = inject(Router);

  readonly id = input.required<string>();
  protected readonly view = signal<ReviewView | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly ingredients = signal<IngredientView[]>([]);
  protected readonly suppliers = signal<SupplierView[]>([]);
  protected readonly selected = signal<number | null>(null);
  protected readonly newIngredient = signal<NewIngredientForm | null>(null);
  protected header: Record<string, string> = {};
  protected chosenSupplier: number | null = null;

  protected readonly kinds = Object.entries(KIND_LABEL);
  protected readonly packageUnits = ['g', 'kg', 'ml', 'l', 'Stk'];
  protected readonly kindLabel = KIND_LABEL;
  protected readonly severityLabel = SEVERITY_LABEL;
  protected readonly unitLabel = BASE_UNIT_LABEL;
  protected readonly edit = edit;
  protected readonly fmt = fmt;
  protected readonly isOpen = isOpen;

  protected readonly docFindings = computed(() => (this.view()?.findings ?? []).filter((f) => f.lineId == null));
  protected readonly canApprove = computed(() => !!this.view()?.editable && this.view()!.counts.blocking === 0);

  constructor() {
    effect(() => this.load(Number(this.id())));
    this.ingredientApi.listIngredients({}).subscribe((i) => this.ingredients.set(i));
    this.supplierApi.listSuppliers({}).subscribe((s) => this.suppliers.set(s));
  }

  load(id: number): void {
    this.api.getReview({ id }).subscribe({
      next: (v) => this.show(v),
      error: (e) => this.error.set(errorMessage(e, 'Beleg nicht gefunden.')),
    });
  }

  private show(v: ReviewView): void {
    this.view.set(v);
    const h = v.header;
    this.header = h
      ? {
          documentType: h.documentType ?? 'INVOICE',
          supplierName: h.supplierName ?? '',
          supplierVatId: h.supplierVatId ?? '',
          supplierIban: h.supplierIban ?? '',
          documentNumber: h.documentNumber ?? '',
          documentDate: h.documentDate ?? '',
          deliveryDate: h.deliveryDate ?? '',
          dueDate: h.dueDate ?? '',
          paymentTerms: h.paymentTerms ?? '',
          totalNet: edit(h.totalNet),
          totalTax: edit(h.totalTax),
          totalGross: edit(h.totalGross),
          referencedDocumentNumber: h.referencedDocumentNumber ?? '',
          taxes: v.taxBreakdown.map((t) => `${edit(t.rate)}; ${edit(t.net)}; ${edit(t.tax)}`).join('\n'),
        }
      : {};
    if (v.document.status === 'UPLOADED' || v.document.status === 'PROCESSING') {
      setTimeout(() => this.load(v.document.id), 2000);
    }
  }

  /** Führt einen Aufruf aus, der die neue Sicht liefert, und zeigt Fehler lesbar an. */
  private run(call: Observable<ReviewView>, after?: (v: ReviewView) => void): void {
    this.busy.set(true);
    this.error.set(null);
    call.subscribe({
      next: (v) => {
        this.busy.set(false);
        this.show(v);
        after?.(v);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  private get docId(): number {
    return this.view()!.document.id;
  }

  // -------------------------------------------------------------- Kopf und Supplier

  saveHeader(): void {
    const h = this.header;
    const taxes = (h['taxes'] ?? '')
      .split('\n')
      .map((row) => row.split(/[;|]/).map((c) => parseDecimal(c.trim())))
      .filter((c) => c.length === 3 && c.every((x) => x !== null))
      .map(([rate, net, tax]) => ({ rate: rate!, net: net!, tax: tax! }));
    const input: HeaderInput = {
      documentType: h['documentType'] as HeaderInput['documentType'],
      supplierName: h['supplierName'] || undefined,
      supplierVatId: h['supplierVatId'] || undefined,
      supplierIban: h['supplierIban'] || undefined,
      documentNumber: h['documentNumber'] || undefined,
      documentDate: h['documentDate'] || undefined,
      deliveryDate: h['deliveryDate'] || undefined,
      dueDate: h['dueDate'] || undefined,
      paymentTerms: h['paymentTerms'] || undefined,
      totalNet: parseDecimal(h['totalNet']) ?? undefined,
      totalTax: parseDecimal(h['totalTax']) ?? undefined,
      totalGross: parseDecimal(h['totalGross']) ?? undefined,
      referencedDocumentNumber: h['referencedDocumentNumber'] || undefined,
      taxBreakdown: taxes,
    };
    this.run(this.api.updateHeader({ id: this.docId, headerInput: input }));
  }

  createSupplier(): void {
    this.run(this.api.chooseSupplier({ id: this.docId, supplierChoiceInput: { create: true } }), () =>
      this.supplierApi.listSuppliers({}).subscribe((s) => this.suppliers.set(s)),
    );
  }

  chooseSupplier(): void {
    if (this.chosenSupplier) {
      this.run(this.api.chooseSupplier({ id: this.docId, supplierChoiceInput: { supplierId: this.chosenSupplier, create: false } }));
    }
  }

  // -------------------------------------------------------------- Positionen

  private input(l: ReviewViewLine, patch: Partial<LineInput> = {}): LineInput {
    return {
      articleNumber: l.articleNumber ?? undefined,
      description: l.description ?? undefined,
      quantity: l.quantity ?? undefined,
      unit: l.unit ?? undefined,
      packageCount: l.packageCount ?? undefined,
      packageContent: l.packageContent ?? undefined,
      packageUnit: (l.packageUnit as LineInput['packageUnit']) ?? undefined,
      netUnitPrice: l.netUnitPrice ?? undefined,
      netTotalPrice: l.netTotalPrice ?? undefined,
      grossUnitPrice: l.grossUnitPrice ?? undefined,
      grossTotalPrice: l.grossTotalPrice ?? undefined,
      taxRate: l.taxRate ?? undefined,
      kind: l.kind as LineInput['kind'],
      ingredientId: l.ingredientId ?? undefined,
      discountTargetId: l.discountTargetId ?? undefined,
      discountTargetConfirmed: l.discountTargetConfirmed,
      creditKind: (l.creditKind as LineInput['creditKind']) ?? undefined,
      originLineItemId: l.originLineItemId ?? undefined,
      ...patch,
    };
  }

  /** Ein Feld einer Position geändert (Ereignis „change“ = nach Verlassen des Felds). */
  changeField(l: ReviewViewLine, field: keyof LineInput, raw: string): void {
    const numeric: (keyof LineInput)[] = ['quantity', 'packageCount', 'packageContent', 'netUnitPrice', 'netTotalPrice', 'grossUnitPrice', 'grossTotalPrice', 'taxRate', 'discountTargetId', 'originLineItemId'];
    const value = numeric.includes(field) ? (parseDecimal(raw) ?? undefined) : raw || undefined;
    this.run(this.api.updateLine({ id: this.docId, lineId: l.id, lineInput: this.input(l, { [field]: value }) }));
  }

  changeIngredient(l: ReviewViewLine, value: string): void {
    if (value === '__new__') {
      this.newIngredient.set({
        lineId: l.id,
        name: l.newIngredientName ?? cleanName(l.description),
        baseUnit: (l.newIngredientBaseUnit as NewIngredientForm['baseUnit']) ?? guessBaseUnit(l.packageUnit ?? l.unit),
      });
      return;
    }
    this.run(this.api.updateLine({ id: this.docId, lineId: l.id, lineInput: this.input(l, { ingredientId: value ? Number(value) : undefined }) }));
  }

  createIngredient(): void {
    const f = this.newIngredient();
    if (!f) {
      return;
    }
    this.run(
      this.api.createIngredientForLine({ id: this.docId, newIngredientInput: { lineId: f.lineId, ingredient: { name: f.name, baseUnit: f.baseUnit } } }),
      () => {
        this.newIngredient.set(null);
        this.ingredientApi.listIngredients({}).subscribe((i) => this.ingredients.set(i));
      },
    );
  }

  addLine(): void {
    this.run(this.api.addLine({ id: this.docId, lineInput: { kind: 'GOODS', quantity: 1 } }));
  }

  deleteLine(l: ReviewViewLine): void {
    if (confirm(`Position ${l.position} „${l.description ?? ''}“ löschen?`)) {
      this.run(this.api.deleteLine({ id: this.docId, lineId: l.id }));
    }
  }

  /** Ähnlich benannte vorhandene Zutaten anzeigen, bevor eine neue angelegt wird (FR-UI-7). */
  similar(name: string): string {
    const n = name.toLowerCase().trim();
    if (n.length < 3) {
      return '–';
    }
    const hits = this.ingredients().filter((i) => {
      const x = i.name.toLowerCase();
      return x.includes(n.slice(0, 4)) || n.includes(x.slice(0, 4));
    });
    return hits.length ? hits.map((i) => i.name).join(', ') : 'keine';
  }

  lineFindings(l: ReviewViewLine): Finding[] {
    return (this.view()?.findings ?? []).filter((f) => f.lineId === l.id);
  }

  lineOf(f: Finding): ReviewViewLine | undefined {
    return this.view()?.lines.find((l) => l.id === f.lineId);
  }

  actions(f: Finding): FindingAction[] {
    return actionsFor(f, this.lineOf(f));
  }

  discountTargets(l: ReviewViewLine): ReviewViewLine[] {
    return (this.view()?.lines ?? []).filter((x) => x.kind === 'GOODS' && x.taxRate === l.taxRate);
  }

  // -------------------------------------------------------------- Befund-Aktionen

  act(f: Finding, a: FindingAction): void {
    const id = this.docId;
    const l = this.lineOf(f);
    switch (a.kind) {
      case 'ack':
        this.run(this.api.acknowledgeFinding({ id, ackInput: { code: f.code as never, lineId: f.lineId ?? undefined } }));
        break;
      case 'fixTotal':
        if (l?.quantity != null && l.netUnitPrice != null) {
          this.run(this.api.updateLine({ id, lineId: l.id, lineInput: this.input(l, { netTotalPrice: round2(l.quantity * l.netUnitPrice) }) }));
        }
        break;
      case 'confirmAssignment':
        if (l) {
          this.run(this.api.updateLine({ id, lineId: l.id, lineInput: this.input(l) }));
        }
        break;
      case 'confirmDiscount':
        if (l) {
          this.run(this.api.updateLine({ id, lineId: l.id, lineInput: this.input(l, { discountTargetConfirmed: true }) }));
        }
        break;
      case 'unlinkDiscount':
        if (l) {
          this.run(this.api.updateLine({ id, lineId: l.id, lineInput: this.input(l, { discountTargetId: undefined, discountTargetConfirmed: false }) }));
        }
        break;
      case 'adoptIban':
        this.run(this.api.adoptIban({ id }));
        break;
      case 'notDuplicate':
        this.run(this.api.decideDuplicate({ id, duplicateDecisionInput: { decision: 'NOT_DUPLICATE' } }));
        break;
      case 'discard':
        if (confirm('Beleg als Dublette verwerfen?')) {
          this.run(this.api.decideDuplicate({ id, duplicateDecisionInput: { decision: 'DISCARD' } }), () => this.next());
        }
        break;
      case 'createSupplier':
        this.createSupplier();
        break;
    }
  }

  // -------------------------------------------------------------- Abschluss

  approve(): void {
    const v = this.view()!;
    const unseen = v.findings.filter((f) => f.severity === 'WARNING' && !f.acknowledged);
    let confirmUnseen = false;
    if (unseen.length) {
      const list = unseen.map((f) => `• ${f.message}${f.position ? ` (Pos. ${f.position})` : ''}`).join('\n');
      if (!confirm(`${unseen.length} Warnungen nicht angesehen:\n${list}\n\nTrotzdem freigeben?`)) {
        return;
      }
      confirmUnseen = true;
    }
    this.run(this.api.approveDocument({ id: v.document.id, approveInput: { confirmUnseenWarnings: confirmUnseen } }), () => this.next());
  }

  reject(): void {
    if (confirm('Beleg ablehnen? Es werden keine Preise gespeichert.')) {
      this.run(this.api.rejectDocument({ id: this.docId }), () => this.next());
    }
  }

  reprocess(): void {
    const v = this.view()!;
    if (v.edited && !confirm('Deine Korrekturen an diesem Beleg gehen verloren. Erneut verarbeiten?')) {
      return;
    }
    this.run(this.api.reprocessDocument({ id: this.docId }));
  }

  /** Nach Freigabe oder Ablehnung automatisch zum nächsten Beleg in Prüfung (FR-UI-2). */
  next(): void {
    const current = this.view()?.document.id;
    this.documentApi.listDocuments({ status: new Set(['IN_REVIEW']) }).subscribe((docs) => {
      const next = docs.filter((d) => d.id !== current).sort((a, b) => a.uploadedAt.localeCompare(b.uploadedAt))[0];
      this.router.navigate(next ? ['/pruefung', next.id] : ['/eingang']);
    });
  }
}

/** Basiseinheit aus der gedruckten Einheit vorbelegen: Liter-Ware → l, Stückware → Stück, sonst kg. */
function guessBaseUnit(unit: string | null): NewIngredientForm['baseUnit'] {
  const u = (unit ?? '').toLowerCase();
  if (['l', 'ml', 'ltr', 'liter'].includes(u)) {
    return 'L';
  }
  if (['stk', 'st', 'stück', 'bund', 'bd'].includes(u)) {
    return 'PIECE';
  }
  return 'KG';
}

/** Vorschlag für einen Zutatennamen aus der Artikelbezeichnung: Gebinde- und Mengenangaben weg. */
function cleanName(description: string | null): string {
  return (description ?? '')
    .replace(/\d+\s*[x×]\s*\d+([.,]\d+)?\s*\w*/gi, '')
    .replace(/\b\d+([.,]\d+)?\s*(kg|g|l|ml|ltr|stk|stück)\b/gi, '')
    .replace(/\b(kiste|sack|karton|krt|kasten|glas|dose|fl|flasche|netz|bund|eimer|ki|sck)\b/gi, '')
    .replace(/\s+/g, ' ')
    .trim();
}
