export * from './audit.service';
import { AuditService } from './audit.service';
export * from './documents.service';
import { DocumentsService } from './documents.service';
export * from './ingredients.service';
import { IngredientsService } from './ingredients.service';
export * from './suppliers.service';
import { SuppliersService } from './suppliers.service';
export const APIS = [AuditService, DocumentsService, IngredientsService, SuppliersService];
