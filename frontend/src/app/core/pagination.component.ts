import { Component, computed, input, model } from '@angular/core';

/** Pagination côté écran d'une liste déjà chargée : « Précédent · page x / y · Suivant ». */
@Component({
  selector: 'app-pagination',
  standalone: true,
  template: `@if (pages() > 1) {
    <div class="pagination">
      <button class="secondaire petit" [disabled]="page() <= 1" (click)="page.set(page() - 1)">‹ Précédent</button>
      <span>Page {{ page() }} / {{ pages() }} · {{ total() }} élément(s)</span>
      <button class="secondaire petit" [disabled]="page() >= pages()" (click)="page.set(page() + 1)">Suivant ›</button>
    </div>
  }`,
  styles: [`.pagination { display: flex; gap: .75rem; align-items: center; justify-content: flex-end; margin-top: .5rem; font-size: .8rem; }`]
})
export class PaginationComponent {
  total = input.required<number>();
  taille = input(10);
  page = model(1);
  pages = computed(() => Math.max(1, Math.ceil(this.total() / this.taille())));
}

/** Tranche de la page demandée, la page étant ramenée dans les bornes si la liste a raccourci. */
export function tranche<T>(liste: T[], page: number, taille: number): T[] {
  const derniere = Math.max(1, Math.ceil(liste.length / taille));
  const p = Math.min(Math.max(1, page), derniere);
  return liste.slice((p - 1) * taille, p * taille);
}
