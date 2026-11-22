export * from './audit.service';
import { AuditService } from './audit.service';
export * from './documents.service';
import { DocumentsService } from './documents.service';
export const APIS = [AuditService, DocumentsService];
