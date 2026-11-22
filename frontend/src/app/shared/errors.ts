import { HttpErrorResponse } from '@angular/common/http';

/** Lesbare Fehlermeldung aus einer Backend-Antwort (ProblemDetail.detail) oder ein Ersatztext. */
export function errorMessage(err: unknown, fallback = 'Aktion fehlgeschlagen.'): string {
  if (err instanceof HttpErrorResponse) {
    const detail = err.error?.detail;
    if (typeof detail === 'string' && detail) {
      return detail;
    }
    if (err.status === 400) {
      return 'Eingabe unvollständig oder ungültig.';
    }
  }
  return fallback;
}
