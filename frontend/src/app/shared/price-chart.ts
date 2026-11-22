import { Component, computed, input, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';

export interface ChartPoint {
  date: string;
  value: number;
  label: string;
}

/**
 * Preisverlauf einer Zutat: eine Serie, Linie 2 px, Punkte ≥ 8 px, zurückhaltende Achsen, Tooltip beim Überfahren.
 * Keine Legende (eine Serie, der Titel benennt sie); die Tabelle darunter ist die Textansicht.
 */
@Component({
  selector: 'app-price-chart',
  imports: [DatePipe, DecimalPipe],
  template: `
    @if (points().length) {
      <div class="chart" (mouseleave)="hover.set(null)">
        <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" role="img" [attr.aria-label]="'Preisverlauf ' + unit()">
          @for (t of ticks(); track $index) {
            <line class="grid" [attr.x1]="PAD_L" [attr.x2]="W - PAD_R" [attr.y1]="t.y" [attr.y2]="t.y" />
            <text class="axis" [attr.x]="PAD_L - 6" [attr.y]="t.y + 4" text-anchor="end">{{ t.value | number: '1.2-2' }}</text>
          }
          <polyline class="line" [attr.points]="path()" />
          @for (p of placed(); track $index) {
            <circle class="hit" [attr.cx]="p.x" [attr.cy]="p.y" r="12" (mouseenter)="hover.set($index)" />
            <circle class="dot" [class.active]="hover() === $index" [attr.cx]="p.x" [attr.cy]="p.y" r="4.5" />
          }
          <text class="axis" [attr.x]="PAD_L" [attr.y]="H - 6">{{ placed()[0].date | date: 'dd.MM.yy' }}</text>
          <text class="axis" [attr.x]="W - PAD_R" [attr.y]="H - 6" text-anchor="end">{{ placed()[placed().length - 1].date | date: 'dd.MM.yy' }}</text>
        </svg>
        @if (hover() !== null) {
          <div class="tip" [style.left.%]="(placed()[hover()!].x / W) * 100" [style.top.%]="(placed()[hover()!].y / H) * 100">
            <strong>{{ placed()[hover()!].value | number: '1.2-4' }} €/{{ unit() }}</strong><br />
            {{ placed()[hover()!].date | date: 'dd.MM.yyyy' }} · {{ placed()[hover()!].label }}
          </div>
        }
      </div>
    } @else {
      <p class="muted">Noch keine Einkäufe.</p>
    }
  `,
  styles: `
    .chart { position: relative; }
    svg { width: 100%; height: auto; display: block; overflow: visible; }
    .grid { stroke: #e6e6e1; stroke-width: 1; }
    .axis { fill: var(--mute); font-size: 12px; }
    .line { fill: none; stroke: var(--accent); stroke-width: 2; stroke-linejoin: round; }
    .dot { fill: var(--accent); stroke: var(--panel); stroke-width: 2; pointer-events: none; }
    .dot.active { r: 6; }
    .hit { fill: transparent; cursor: pointer; }
    .tip { position: absolute; transform: translate(-50%, -120%); background: var(--ink); color: #fff; font-size: 12px;
      padding: 4px 8px; border-radius: 4px; pointer-events: none; white-space: nowrap; }
  `,
})
export class PriceChart {
  readonly points = input.required<ChartPoint[]>();
  readonly unit = input('');
  protected readonly hover = signal<number | null>(null);
  protected readonly W = 1000;
  protected readonly H = 240;
  protected readonly PAD_L = 46;
  protected readonly PAD_R = 12;
  private readonly PAD_T = 12;
  private readonly PAD_B = 24;

  private readonly range = computed(() => {
    const v = this.points().map((p) => p.value);
    const min = Math.min(...v);
    const max = Math.max(...v);
    const pad = (max - min) * 0.15 || max * 0.1 || 1;
    return { lo: Math.max(0, min - pad), hi: max + pad };
  });

  protected readonly placed = computed(() => {
    const pts = [...this.points()].sort((a, b) => a.date.localeCompare(b.date));
    const t0 = Date.parse(pts[0].date);
    const t1 = Date.parse(pts[pts.length - 1].date);
    const { lo, hi } = this.range();
    return pts.map((p) => ({
      ...p,
      x: this.PAD_L + (t1 === t0 ? 0.5 : (Date.parse(p.date) - t0) / (t1 - t0)) * (this.W - this.PAD_L - this.PAD_R),
      y: this.PAD_T + (1 - (p.value - lo) / (hi - lo)) * (this.H - this.PAD_T - this.PAD_B),
    }));
  });

  protected readonly path = computed(() => this.placed().map((p) => `${p.x},${p.y}`).join(' '));

  protected readonly ticks = computed(() => {
    const { lo, hi } = this.range();
    return [0, 0.5, 1].map((f) => ({
      value: lo + (hi - lo) * (1 - f),
      y: this.PAD_T + f * (this.H - this.PAD_T - this.PAD_B),
    }));
  });
}
