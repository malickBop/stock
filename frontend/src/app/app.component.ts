import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

@Component({ selector: 'app-root', standalone: true, imports: [RouterOutlet], template: '<router-outlet />' })
/** Composant racine : affiche la page correspondant à l'adresse (routeur Angular). */
export class AppComponent {}
