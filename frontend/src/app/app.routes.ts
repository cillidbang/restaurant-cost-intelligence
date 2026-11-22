import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'eingang' },
  { path: 'eingang', title: 'Eingang', loadComponent: () => import('./pages/eingang').then((m) => m.Eingang) },
  { path: 'belege', title: 'Belege', loadComponent: () => import('./pages/belege').then((m) => m.Belege) },
  { path: 'pruefung/:id', title: 'Prüfung', loadComponent: () => import('./pages/pruefung').then((m) => m.Pruefung) },
  { path: 'belege/:id', title: 'Beleg', loadComponent: () => import('./pages/beleg-detail').then((m) => m.BelegDetail) },
  { path: 'zutaten', title: 'Zutaten', loadComponent: () => import('./pages/zutaten').then((m) => m.Zutaten) },
  { path: 'zutaten/:id', title: 'Zutat', loadComponent: () => import('./pages/zutat-detail').then((m) => m.ZutatDetail) },
  { path: 'supplier', title: 'Supplier', loadComponent: () => import('./pages/supplier').then((m) => m.Supplier) },
  { path: 'rezepte', title: 'Rezepte', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 6, text: 'Rezepte und Grundrezepte' } },
  { path: 'gerichte', title: 'Gerichte', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 6, text: 'Gerichte und Kalkulation' } },
  { path: 'einstellungen', title: 'Einstellungen', loadComponent: () => import('./pages/placeholder').then((m) => m.Placeholder), data: { slice: 11, text: 'Systemeinstellungen' } },
  { path: 'protokoll', title: 'Änderungsprotokoll', loadComponent: () => import('./pages/protokoll').then((m) => m.Protokoll) },
  { path: '**', redirectTo: 'eingang' },
];
