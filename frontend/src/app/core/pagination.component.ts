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

/** Zone « Rechercher » d'une liste paginée : filtre pendant la saisie, bouton « Rechercher » (ou Entrée) et « Effacer ». */
@Component({
  selector: 'app-recherche',
  standalone: true,
  host: { class: 'espace' },
  template: `<form class="recherche" role="search" (submit)="$event.preventDefault(); liste().chercher(champ.value)">
    <label class="champ" [attr.for]="id">Rechercher</label>
    <div class="saisie">
      <input #champ [id]="id" type="search" [value]="liste().recherche()" [placeholder]="indication()" (input)="liste().chercher(champ.value)">
      <button type="submit" title="Rechercher"><svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true"><circle cx="10.5" cy="10.5" r="6.5" fill="none" stroke="currentColor" stroke-width="2.4"/><path d="M15.5 15.5 21 21" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/></svg> Rechercher</button>
      @if (liste().recherche()) { <button type="button" class="secondaire" (click)="champ.value = ''; liste().chercher('')">Effacer</button> }
    </div>
    @if (liste().recherche()) { <small>{{ liste().filtrees().length }} résultat(s)</small> }
  </form>`,
  styles: [`:host { flex: 1 1 380px; min-width: 0; }
    .recherche { display: flex; flex-direction: column; gap: .25rem; }
    .recherche label.champ { min-width: 0; }
    .saisie { display: flex; gap: .4rem; }
    .saisie input { flex: 1; min-width: 160px; }
    .saisie button { display: inline-flex; align-items: center; gap: .35rem; white-space: nowrap; }
    small { color: var(--gris-600); font-size: .75rem; }`]
})
export class RechercheComponent {
  private static compteur = 0;
  readonly id = 'recherche-' + ++RechercheComponent.compteur;
  liste = input.required<ListePaginee<any>>();
  indication = input('N°, libellé, structure…');
}
