import { Component, computed, inject, input, signal, effect } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { DomSanitizer } from '@angular/platform-browser';

/** Zeigt die Originaldatei eines Belegs: PDF im Browser-Viewer, Bilder direkt, XML als Text. */
@Component({
  selector: 'app-original-viewer',
  template: `
    @if (isPdf()) {
      <iframe [src]="safeUrl()" title="Original"></iframe>
    } @else if (isImage()) {
      <img [src]="url()" alt="Original" />
    } @else {
      <pre>{{ text() }}</pre>
    }
    <p><a [href]="url()" target="_blank" rel="noopener">Original in neuem Tab öffnen</a></p>
  `,
  styles: `
    iframe { width: 100%; height: 80vh; border: 1px solid var(--line); background: #fff; }
    img { max-width: 100%; border: 1px solid var(--line); }
    pre { max-height: 80vh; overflow: auto; background: #fff; padding: 10px; border: 1px solid var(--line); font-size: 12px; }
  `,
})
export class OriginalViewer {
  private readonly http = inject(HttpClient);
  private readonly sanitizer = inject(DomSanitizer);
  readonly documentId = input.required<number>();
  readonly mediaType = input<string | undefined>();
  protected readonly url = computed(() => `/api/documents/${this.documentId()}/file`);
  protected readonly safeUrl = computed(() => this.sanitizer.bypassSecurityTrustResourceUrl(this.url()));
  protected readonly isPdf = computed(() => this.mediaType() === 'application/pdf');
  protected readonly isImage = computed(() => (this.mediaType() ?? '').startsWith('image/'));
  protected readonly text = signal('');

  constructor() {
    effect(() => {
      if (this.mediaType() && !this.isPdf() && !this.isImage()) {
        this.http.get(this.url(), { responseType: 'text' }).subscribe((t) => this.text.set(t));
      }
    });
  }
}
