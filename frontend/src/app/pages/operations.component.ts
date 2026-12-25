import { Component, computed, inject, input, signal, effect, untracked } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { DateFrPipe, FcfaPipe, LibellePipe } from '../core/format.pipes';
import { MODULES, SOUS_TYPES, STATUTS_WORKFLOW, TYPES_MOUVEMENT } from '../core/libelles';
import { Mouvement } from '../core/models';
import { ListePaginee, PaginationComponent, RechercheComponent } from '../core/pagination.component';

/** Liste des opérations d'une famille (entrées, mouvements internes ou sorties) avec accès à la saisie. */
@Component({
  selector: 'app-operations',
  standalone: true,
  imports: [RouterLink, FcfaPipe, DateFrPipe, LibellePipe, PaginationComponent, RechercheComponent],
  template: `
  @if (def(); as m) {
    <h1>{{ m.titre }}</h1>
    <p class="sous-titre">Saisie des opérations et suivi de leurs pièces justificatives</p>
    @if (!auth.peut(m.voir)) { <p class="carte">Ce module est désactivé pour votre profil par l'administrateur.</p> } @else {
    @if (saisie()) { <div class="grille">
      @for (o of m.operations; track o.cle) { @if (auth.peut(o.hab)) {
        <a class="carte op" [routerLink]="['/operations', module(), o.cle, 'nouveau']"><strong>{{ o.titre }}</strong><small>{{ o.modele }}</small><span>+ Nouvelle saisie</span></a>
      } }
    </div> }
    <h2>Opérations enregistrées</h2>
    <div class="carte ligne"><app-recherche [liste]="ops" indication="N°, date, structure, nature, pièce, tiers, statut" /></div>
    <div class="table-defile"><table class="donnees">
      <thead><tr><th>N°</th><th>Date</th><th>Structure</th><th>Nature</th><th class="masquer-mobile">Pièce / tiers</th><th class="num">Montant</th><th>Statut pièce</th></tr></thead>
      <tbody>@for (x of ops.elements(); track x.id) {
        <tr class="cliquable" [routerLink]="['/mouvements', x.id]"><td>{{ x.numero }}</td><td>{{ x.dateMouvement | dateFr }}</td><td>{{ x.structureCode }}</td>
          <td>{{ x.typeMouvement | lib: types }} — {{ x.sousType | lib: sousTypes }}</td><td class="masquer-mobile">{{ x.referencePiece }} {{ x.tiers }}</td>
          <td class="num">{{ x.montantTotal | fcfa }}</td><td><span class="badge {{ x.statutDocument }}">{{ x.statutDocument | lib: statuts }}</span></td></tr>
      } @empty { <tr><td colspan="7" class="vide">Aucune opération</td></tr> }</tbody></table></div>
    <app-pagination [total]="ops.filtrees().length" [taille]="ops.taille" [(page)]="ops.page" />
  } }`,
  styles: [`.op { text-decoration: none; color: inherit; display: flex; flex-direction: column; gap: .3rem; } .op small { color: var(--gris-600); }
    .op span { color: var(--vert-700); font-weight: 600; margin-top: .3rem; } .op:hover { background: var(--vert-50); }`]
})
export class OperationsComponent {
  private api = inject(ApiService);
  auth = inject(AuthService);
  module = input.required<string>();
  saisie = () => this.auth.a('ADMIN', 'COMPTABLE_PRINCIPAL', 'COMPTABLE_SECONDAIRE', 'MAGASINIER');
  def = computed(() => MODULES[this.module()]);
  private tous = signal<Mouvement[]>([]);
  liste = computed(() => {
    const types = new Set((this.def()?.operations ?? []).map(o => o.type));
    return this.tous().filter(m => types.has(m.typeMouvement));
  });
  ops = new ListePaginee(this.liste, x => [x.numero, x.dateMouvement, x.dateMouvement?.split('-').reverse().join('/'), x.structureCode,
    TYPES_MOUVEMENT[x.typeMouvement], SOUS_TYPES[x.sousType], x.referencePiece, x.tiers, STATUTS_WORKFLOW[x.statutDocument ?? ''], x.montantTotal]);
  types = TYPES_MOUVEMENT; sousTypes = SOUS_TYPES; statuts = STATUTS_WORKFLOW;

  constructor() {
    effect(() => { this.module(); untracked(() => this.ops.chercher('')); });
    effect(() => { if (this.auth.peut(this.def()?.voir ?? '')) this.api.get<Mouvement[]>('/mouvements').subscribe(l => this.tous.set(l)); });
  }
}
