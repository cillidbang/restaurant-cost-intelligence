import { Component, HostListener, computed, effect, inject, input, signal } from '@angular/core';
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
import { Snippet } from '../review/snippet';
import { LlmBanner } from '../shared/llm-banner';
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
  imports: [FormsModule, RouterLink, DecimalPipe, OriginalViewer, Snippet, LlmBanner],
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

  /** Ansicht: „Befund für Befund“ (Standard, FR-UI-3) oder „Alle Positionen“ (FR-UI-5); je Browser gemerkt. */
  protected readonly mode = signal<'cards' | 'table'>(readMode());
  protected readonly showOriginal = signal(false);
  private readonly skipped = signal<string[]>([]);
  private readonly openAtStart = signal<{ id: number; count: number } | null>(null);

  /** Offene Befunde in Bearbeitungsreihenfolge: Dublette, blockierend, Warnung; zurückgestellte ans Ende. */
  protected readonly queue = computed(() => {
    const open = (this.view()?.findings ?? []).filter(isOpen);
    const rank = (f: Finding) => (f.code === 'DUPLICATE_INVOICE_NUMBER' ? 0 : f.severity === 'BLOCKING' ? 1 : 2);
    const sorted = [...open].sort((a, b) => rank(a) - rank(b) || (a.position ?? 0) - (b.position ?? 0));
    const later = this.skipped();
    return [...sorted.filter((f) => !later.includes(key(f))), ...sorted.filter((f) => later.includes(key(f)))];
  });
  protected readonly current = computed(() => this.queue()[0] ?? null);
  protected readonly currentLine = computed(() => {
    const f = this.current();
    return f ? this.lineOf(f) : undefined;
  });
  protected readonly progress = computed(() => {
    const start = this.openAtStart();
    const open = this.queue().length;
    const total = Math.max(start?.count ?? open, open);
    return { done: total - open, total };
  });
  protected readonly goodsCount = computed(() => (this.view()?.lines ?? []).filter((l) => l.kind === 'GOODS').length);
  protected readonly greenLines = computed(() => (this.view()?.lines ?? []).filter((l) => !l.severity));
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
    if (this.openAtStart()?.id !== v.document.id) {
      this.openAtStart.set({ id: v.document.id, count: v.findings.filter(isOpen).length });
      this.skipped.set([]);
    }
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
  private run(call: Observable<ReviewView>, after?: (v: ReviewView) => void, failed?: () => void): void {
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
        failed?.();
      },
    });
  }

  private get docId(): number {
    return this.view()!.document.id;
  }

  setMode(mode: 'cards' | 'table'): void {
    this.mode.set(mode);
    try {
      localStorage.setItem('rci.reviewMode', mode);
    } catch {
      /* ohne Speicher bleibt die Wahl nur für diese Sitzung */
    }
  }

  skip(): void {
    const f = this.current();
    if (f) {
      this.skipped.update((s) => [...s.filter((k) => k !== key(f)), key(f)]);
    }
  }

  acceptProposals(): void {
    this.run(this.api.acceptProposals({ id: this.docId }));
  }

  /** Tastatur in „Befund für Befund“ (FR-UI-4): 1–4 Aktionen, S später, O Original, F freigeben, N nächster Beleg. */
  @HostListener('document:keydown', ['$event'])
  onKey(e: KeyboardEvent): void {
    const target = e.target as HTMLElement;
    if (this.mode() !== 'cards' || e.ctrlKey || e.metaKey || e.altKey || target.closest('input, select, textarea, [contenteditable]')) {
      return;
    }
    const k = e.key.toLowerCase();
    const f = this.current();
    if (/^[1-4]$/.test(k) && f && this.view()?.editable) {
      const a = this.actions(f)[Number(k) - 1];
      if (a) {
        e.preventDefault();
        this.act(f, a);
      }
    } else if (k === 's') {
      this.skip();
    } else if (k === 'o') {
      this.showOriginal.update((x) => !x);
    } else if (k === 'f' && this.canApprove()) {
      e.preventDefault();
      this.approve();
    } else if (k === 'n') {
      this.next();
    }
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

  /**
   * Ein Feld einer Position geändert (Ereignis „change“ = nach Verlassen des Felds). Änderungen werden nacheinander
   * gesendet und jeweils auf dem neuesten Stand der Zeile aufgebaut – sonst überschreibt beim schnellen Wechsel
   * zwischen Feldern eine Antwort die gerade gemachte Eingabe.
   */
  changeField(l: ReviewViewLine, field: keyof LineInput, raw: string): void {
    const numeric: (keyof LineInput)[] = ['quantity', 'packageCount', 'packageContent', 'netUnitPrice', 'netTotalPrice', 'grossUnitPrice', 'grossTotalPrice', 'taxRate', 'discountTargetId', 'originLineItemId'];
    const value = numeric.includes(field) ? (parseDecimal(raw) ?? undefined) : raw || undefined;
    this.updateLineQueued(l.id, { [field]: value });
  }

  private lineQueue: Promise<void> = Promise.resolve();

  private updateLineQueued(lineId: number, patch: Partial<LineInput>): void {
    this.lineQueue = this.lineQueue.then(
      () =>
        new Promise<void>((done) => {
          const current = this.view()?.lines.find((x) => x.id === lineId);
          if (!current) {
            done();
            return;
          }
          this.run(this.api.updateLine({ id: this.docId, lineId, lineInput: this.input(current, patch) }), () => done(), () => done());
        }),
    );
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
    const v = this.view();
    if (f.code === 'HEADER_MISSING' && v && !v.supplier && v.header?.supplierName) {
      return [{ label: `Supplier „${v.header.supplierName}“ anlegen`, kind: 'createSupplier', primary: true }];
    }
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
    const correction = (this.view()?.revisionNumber ?? 1) > 1;
    const question = correction
      ? 'Korrektur verwerfen? Die bisher freigegebene Fassung bleibt gültig.'
      : 'Beleg ablehnen? Es werden keine Preise gespeichert.';
    if (confirm(question)) {
      this.run(this.api.rejectDocument({ id: this.docId }), () => (correction ? undefined : this.next()));
    }
  }

  /** Korrektur nach Freigabe (FR-DOC-8): neue Revision; bei Freigabe ersetzt sie die Preise der alten. */
  reopen(): void {
    if (confirm('Beleg korrigieren? Es entsteht eine neue Revision; die Preise der bisherigen werden bei Freigabe ersetzt.')) {
      this.run(this.api.reopenDocument({ id: this.docId }));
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

function key(f: Finding): string {
  return `${f.code}|${f.lineId ?? ''}`;
}

function readMode(): 'cards' | 'table' {
  try {
    return localStorage.getItem('rci.reviewMode') === 'table' ? 'table' : 'cards';
  } catch {
    return 'cards';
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
