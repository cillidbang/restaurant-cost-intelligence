import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'eingang' },
  { path: 'eingang', title: 'Eingang', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 2, text: 'Belege hochladen und prüfen' } },
  { path: 'belege', title: 'Belege', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 2, text: 'Belegarchiv' } },
  { path: 'zutaten', title: 'Zutaten', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 3, text: 'Zutaten, Basiseinheiten, Umrechnungsregeln' } },
  { path: 'supplier', title: 'Supplier', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 3, text: 'Supplier-Stammdaten' } },
  { path: 'rezepte', title: 'Rezepte', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 6, text: 'Rezepte und Grundrezepte' } },
  { path: 'gerichte', title: 'Gerichte', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 6, text: 'Gerichte und Kalkulation' } },
  { path: 'einstellungen', title: 'Einstellungen', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 11, text: 'Systemeinstellungen' } },
  { path: 'protokoll', title: 'Änderungsprotokoll', loadComponent: () => import('./pages/protokoll').then((m) => m.Protokoll) },
  { path: '**', redirectTo: 'eingang' },
];
