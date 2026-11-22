import { Component } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly nav = [
    { path: '/eingang', label: 'Eingang' },
    { path: '/belege', label: 'Belege' },
    { path: '/zutaten', label: 'Zutaten' },
    { path: '/supplier', label: 'Supplier' },
    { path: '/rezepte', label: 'Rezepte' },
    { path: '/gerichte', label: 'Gerichte' },
    { path: '/einstellungen', label: 'Einstellungen' },
    { path: '/protokoll', label: 'Protokoll' },
  ];
}
