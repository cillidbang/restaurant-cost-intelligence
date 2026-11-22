import { DocumentSummary } from '../api/model/documentSummary';

type Status = DocumentSummary['status'];

const LABELS: Record<string, string> = {
  UPLOADED: 'hochgeladen',
  PROCESSING: 'in Verarbeitung',
  IN_REVIEW: 'in Prüfung',
  APPROVED: 'freigegeben',
  REJECTED: 'abgelehnt',
  FAILED: 'fehlgeschlagen',
};

export function statusLabel(status: Status | undefined): string {
  return status ? (LABELS[status] ?? status) : '';
}

export const ALL_STATUSES = Object.keys(LABELS) as Status[];
