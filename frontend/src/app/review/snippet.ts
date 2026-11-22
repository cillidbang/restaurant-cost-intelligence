import { Component, computed, input } from '@angular/core';

/**
 * Ausschnitt des Originals um die Quellzeilen einer Position (FR-UI-3). {@code box}: „Seite;x0;y0;x1;y1;Breite;Höhe“
 * in Seitenkoordinaten. Die Seite wird auf die volle Breite skaliert und vertikal auf die Zeile beschnitten.
 */
@Component({
  selector: 'app-snippet',
  template: `
    @if (geometry(); as g) {
      <div class="snip" [style.padding-bottom.%]="g.heightPct">
        <img [src]="'/api/documents/' + documentId() + '/pages/' + g.page" alt="Ausschnitt aus dem Original"
          [style.top.%]="-g.topPct" />
        <div class="mark" [style.top.%]="g.markTopPct" [style.height.%]="g.markHeightPct" [style.left.%]="g.leftPct" [style.width.%]="g.widthPct"></div>
      </div>
    } @else {
      <p class="muted">Kein Ausschnitt verfügbar – Taste <kbd>O</kbd> zeigt das ganze Original.</p>
    }
  `,
  styles: `
    .snip { position: relative; width: 100%; height: 0; overflow: hidden; border: 1px solid var(--line); border-radius: 6px; background: #fff; }
    img { position: absolute; left: 0; width: 100%; }
    .mark { position: absolute; border: 2px solid #e0b800; background: #fff3a644; border-radius: 3px; }
    kbd { font: 11px ui-monospace, monospace; border: 1px solid var(--line); border-radius: 3px; padding: 0 4px; }
  `,
})
export class Snippet {
  readonly documentId = input.required<number>();
  readonly box = input<string | null>(null);

  /** Prozentwerte relativ zur Containerbreite (padding-bottom-Trick), damit die Größe ohne Messen stimmt. */
  protected readonly geometry = computed(() => {
    const b = this.box();
    if (!b) {
      return null;
    }
    const [page, x0, y0, x1, y1, w, h] = b.split(';').map(Number);
    if (!w || !h) {
      return null;
    }
    const top = Math.max(0, y0 - 34);
    const bottom = Math.min(h, y1 + 14);
    return {
      page,
      heightPct: ((bottom - top) / w) * 100,
      topPct: (top / (bottom - top)) * 100,
      markTopPct: ((y0 - 3 - top) / (bottom - top)) * 100,
      markHeightPct: ((y1 - y0 + 6) / (bottom - top)) * 100,
      leftPct: (Math.max(0, x0 - 4) / w) * 100,
      widthPct: ((x1 - x0 + 8) / w) * 100,
    };
  });
}
