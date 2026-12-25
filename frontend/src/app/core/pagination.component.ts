import { Component, computed, input, model, signal } from '@angular/core';

/** Pagination côté écran d'une liste déjà chargée : « Précédent · page x / y · Suivant ». */
@Component({
  selector: 'app-pagination',
  standalone: true,
  template: `@if (pages() > 1) {
    <div class="pagination">
      <button class="secondaire petit" [disabled]="courante() <= 1" (click)="page.set(courante() - 1)">‹ Précédent</button>
      <span>Page {{ courante() }} / {{ pages() }} · {{ total() }} élément(s)</span>
      <button class="secondaire petit" [disabled]="courante() >= pages()" (click)="page.set(courante() + 1)">Suivant ›</button>
    </div>
  }`,
  styles: [`.pagination { display: flex; gap: .75rem; align-items: center; justify-content: flex-end; margin-top: .5rem; font-size: .8rem; }`]
})
export class PaginationComponent {
  total = input.required<number>();
  taille = input(10);
  page = model(1);
  pages = computed(() => Math.max(1, Math.ceil(this.total() / this.taille())));
  /** Page affichée, ramenée dans les bornes comme dans `tranche` quand la liste a raccourci. */
  courante = computed(() => Math.min(Math.max(1, this.page()), this.pages()));
}

/** Tranche de la page demandée, la page étant ramenée dans les bornes si la liste a raccourci. */
export function tranche<T>(liste: T[], page: number, taille: number): T[] {
  const derniere = Math.max(1, Math.ceil(liste.length / taille));
  const p = Math.min(Math.max(1, page), derniere);
  return liste.slice((p - 1) * taille, p * taille);
}

/** Texte en minuscules sans accents, pour une recherche tolérante (« reforme » trouve « Réforme »). */
export function normaliser(texte: unknown): string {
  return String(texte ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}

/** Liste chargée à l'écran, filtrée par une recherche libre puis découpée en pages. */
export class ListePaginee<T> {
  recherche = signal('');
  page = signal(1);
  filtrees = computed(() => {
    const mots = normaliser(this.recherche()).split(/\s+/).filter(m => m);
    if (!mots.length) return this.source();
    return this.source().filter(x => { const t = normaliser(this.champs(x).join(' ')); return mots.every(m => t.includes(m)); });
  });
  elements = computed(() => tranche(this.filtrees(), this.page(), this.taille));

  constructor(private source: () => T[], private champs: (x: T) => unknown[], readonly taille = 20) {}

  chercher(texte: string) { this.recherche.set(texte); this.page.set(1); }
}

/** Zone « Rechercher » d'une liste paginée. */
@Component({
  selector: 'app-recherche',
  standalone: true,
  template: `<label class="champ espace">Rechercher <input type="search" [value]="liste().recherche()" [placeholder]="indication()"
    (input)="liste().chercher($any($event.target).value)"></label>`
})
export class RechercheComponent {
  liste = input.required<ListePaginee<any>>();
  indication = input('N°, libellé, structure…');
}
