import { Component, input } from '@angular/core';

/** Platzhalter für Bereiche, die in einem späteren Umsetzungsschnitt entstehen. */
@Component({
  selector: 'app-placeholder',
  template: `<h1>{{ text() }}</h1>
    <p class="muted">Dieser Bereich entsteht in Umsetzungsschnitt {{ slice() }}.</p>`,
})
export class Placeholder {
  readonly text = input<string>('');
  readonly slice = input<number>(0);
}
