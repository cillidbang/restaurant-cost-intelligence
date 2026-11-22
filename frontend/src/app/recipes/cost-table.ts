import { Component, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { Cost } from '../api/model/cost';
import { UNIT_LABEL } from './components-editor';

/** Kostenaufschlüsselung je Bestandteil (FR-UI-14). */
@Component({
  selector: 'app-cost-table',
  imports: [DecimalPipe],
  template: `
    @if (cost(); as c) {
      @if (!c.complete) {
        <div class="incomplete"><strong>Unvollständig</strong> – Teilsumme ohne: {{ c.missing.join('; ') }}</div>
      }
      @if (c.stale.length) {
        <div class="muted">Veraltete Preise (kein Einkauf im Betrachtungszeitraum): {{ c.stale.join(', ') }}</div>
      }
      <table class="data">
        <thead><tr><th>Bestandteil</th><th class="num">Menge</th><th class="num">Verwertbar</th><th class="num">Einkauf</th><th class="num">Preis je Einheit</th><th class="num">Kosten</th></tr></thead>
        <tbody>
          @for (l of c.components; track $index) {
            <tr>
              <td>{{ l.name }} @if (l.baseRecipeId) { <span class="muted">Grundrezept</span> }</td>
              <td class="num">{{ l.quantity | number: '1.0-3' }} {{ units[l.unit] }}</td>
              <td class="num">{{ l.usablePercent | number: '1.0-1' }} %</td>
              <td class="num">@if (l.purchaseQuantity != null) { {{ l.purchaseQuantity | number: '1.0-4' }} {{ l.purchaseUnit }} }</td>
              <td class="num">@if (l.unitPrice != null) { {{ l.unitPrice | number: '1.2-4' }} € } @if (l.stale) { <span class="stale">veraltet</span> }</td>
              <td class="num">
                @if (l.cost != null) { {{ l.cost | number: '1.2-4' }} € } @else { <span class="problem">{{ l.problem }}</span> }
              </td>
            </tr>
          }
          <tr class="sum"><td colspan="5">Summe{{ c.complete ? '' : ' (Teilsumme)' }}</td><td class="num">{{ c.total | number: '1.2-4' }} €</td></tr>
        </tbody>
      </table>
    }
  `,
  styles: `
    .incomplete { background: var(--yellow-bg); color: var(--yellow); padding: 6px 10px; border-radius: 6px; margin-bottom: 6px; }
    .stale { font-size: 11px; color: var(--yellow); } .problem { color: var(--red); font-size: 12px; }
    tr.sum td { font-weight: 600; }
  `,
})
export class CostTable {
  readonly cost = input<Cost | null>(null);
  protected readonly units = UNIT_LABEL;
}
