import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { DateFrPipe, FcfaPipe, QtePipe } from '../core/format.pipes';
import { ApercuReprise, ArticleReprise, ChampReprise, Reprise, TableauDetecte } from '../core/models';
import { NotificationService } from '../core/notification.service';
import { ReferentielStore } from '../core/referentiel.store';

const CHAMPS: { cle: ChampReprise; libelle: string }[] = [
  { cle: 'DESIGNATION', libelle: 'Désignation' }, { cle: 'QUANTITE', libelle: 'Quantité' }, { cle: 'PRIX_UNITAIRE', libelle: 'Prix unitaire' },
  { cle: 'MONTANT', libelle: 'Valeur' }, { cle: 'DATE', libelle: 'Date' }, { cle: 'NUMERO_BON', libelle: 'N° de bon' },
  { cle: 'TIERS', libelle: 'Fournisseur / détenteur' }, { cle: 'REFERENCE', libelle: 'Référence (marché, BL)' },
  { cle: 'OBSERVATION', libelle: 'Observation' }, { cle: 'IDENTIFIANT', libelle: 'Immatriculation / n° de série' }
];

/** Reprise des états tenus avant la plateforme : import d'un classeur, choix des colonnes, aperçu et intégration à l'existant. */
@Component({
  selector: 'app-reprises',
  standalone: true,
  imports: [FormsModule, RouterLink, DateFrPipe, FcfaPipe, QtePipe],
  template: `
  <h1>Reprise des états antérieurs</h1>
  <p class="sous-titre">Importez un classeur Excel tenu avant la plateforme (fiches d'entrées et de sorties) : les quantités restantes
    (entrées − sorties) entrent dans l'existant du service en « report à nouveau ». Le fichier original est conservé.</p>

  <div class="carte ligne">
    <label class="champ">Service <select [(ngModel)]="structureId"><option [ngValue]="null">— Choisir —</option>
      @for (s of ref.structures(); track s.id) { <option [ngValue]="s.id">{{ s.code }} — {{ s.sigle || s.libelle }}</option> }</select></label>
    <label class="champ">Classeur (.xlsx, .xls) <input type="file" accept=".xlsx,.xls" (change)="choisir($event)"></label>
    <button (click)="importer()" [disabled]="!structureId || !fichier || occupe()">Importer et analyser</button>
  </div>

  @if (reprise(); as r) {
    <div class="carte">
      <h3>{{ r.nomFichier }} · {{ r.structureCode }}</h3>
      @if (!r.tableaux?.length) { <p class="vide">Aucun tableau reconnu : le classeur doit comporter une ligne de titres (désignation, quantité, prix…).</p> }
      @for (t of r.tableaux; track $index) {
        <div class="tableau">
          <h4>Feuille « {{ t.tableau.feuille }} »@if (t.titre) { — {{ t.titre }} } · colonnes {{ t.colonnes[0].lettre }} à {{ t.colonnes[t.colonnes.length - 1].lettre }} · {{ t.nbLignes }} lignes</h4>
          <div class="ligne">
            <label class="champ">Nature <select [(ngModel)]="t.tableau.nature" (ngModelChange)="invalider()">
              <option value="ENTREES">Entrées (acquisitions)</option><option value="SORTIES">Sorties (affectations, sorties définitives)</option>
              <option value="IGNORER">Ne pas reprendre</option></select></label>
            <label class="champ">Désignation par défaut <input [(ngModel)]="t.tableau.designationParDefaut" (ngModelChange)="invalider()"
              placeholder="si aucune colonne de désignation"></label>
          </div>
          @if (t.tableau.nature !== 'IGNORER') {
            <div class="grille-champs">
              @for (c of champs; track c.cle) {
                <label class="champ">{{ c.libelle }} <select [ngModel]="t.tableau.colonnes[c.cle] ?? null" (ngModelChange)="t.tableau.colonnes[c.cle] = $event; invalider()">
                  <option [ngValue]="null">—</option>
                  @for (col of t.colonnes; track col.index) { <option [ngValue]="col.index">{{ col.lettre }} — {{ col.entete || '(sans titre)' }}</option> }
                </select></label>
              }
            </div>
            <div class="table-defile"><table class="donnees petit">
              <thead><tr>@for (col of t.colonnes; track col.index) { <th>{{ col.lettre }} · {{ col.entete }}</th> }</tr></thead>
              <tbody>@for (l of t.apercu; track $index) { <tr>@for (v of l; track $index) { <td>{{ v }}</td> }</tr> }</tbody>
            </table></div>
          }
        </div>
      }
      @if (r.statut === 'ANALYSE' && r.tableaux?.length) { <button (click)="calculer()" [disabled]="occupe()">Calculer l'aperçu</button> }
    </div>
  }

  @if (apercu(); as a) {
    <div class="carte">
      <h3>Aperçu de la reprise</h3>
      <div class="ligne kpis">
        <div><small>Lignes d'entrée lues</small><strong>{{ a.lignesEntree }}</strong></div>
        <div><small>Lignes de sortie lues</small><strong>{{ a.lignesSortie }}</strong></div>
        <div><small>Total des entrées</small><strong>{{ a.montantEntrees | fcfa }}</strong></div>
        <div><small>Sorties déduites</small><strong>{{ a.montantSorties | fcfa }}</strong></div>
        <div><small>Existant repris</small><strong>{{ a.montantReste | fcfa }}</strong></div>
      </div>
      @if (a.anomalies.length) {
        <details open><summary>{{ a.anomalies.length }} point(s) à vérifier</summary>
          <ul class="anomalies">@for (x of a.anomalies; track $index) { <li><small>{{ x.feuille }}@if (x.ligne) {, ligne {{ x.ligne }}}</small> : {{ x.message }}</li> }</ul>
        </details>
      }
      <div class="ligne">
        <label class="champ">Date de reprise <input type="date" [(ngModel)]="dateReprise"></label>
        <label class="champ"><span><input type="checkbox" [(ngModel)]="voirSoldes"> Afficher les articles entièrement sortis</span></label>
      </div>
      <div class="table-defile"><table class="donnees">
        <thead><tr><th>Désignation</th><th>Origine</th><th class="num">Entré</th><th class="num">Sorti</th><th class="num">Reste</th>
          <th class="num">Prix unitaire</th><th class="num">Valeur reprise</th><th>Compte de la nomenclature</th></tr></thead>
        <tbody>@for (art of articlesAffiches(); track art.cle) { <tr [class.solde]="art.reste <= 0">
          <td>{{ art.designation }}@if (art.identifiant) { <br><small>{{ art.identifiant }}</small> }</td>
          <td><small>{{ art.origine }}</small></td>
          <td class="num">{{ art.quantiteEntree | qte }}</td><td class="num">{{ art.quantiteSortie | qte }}</td><td class="num"><strong>{{ art.reste | qte }}</strong></td>
          <td class="num">{{ art.prixUnitaire | fcfa }}</td><td class="num">{{ art.montantReste | fcfa }}</td>
          <td>@if (art.reste > 0) {
            <select [ngModel]="comptes[art.cle] ?? art.compteId ?? null" (ngModelChange)="comptes[art.cle] = $event" [class.manquant]="!(comptes[art.cle] ?? art.compteId)">
              <option [ngValue]="null">— À choisir —</option>
              @for (c of ref.comptes(); track c.id) { <option [ngValue]="c.id">{{ c.numeroComplet }} — {{ c.libelle }}</option> }
            </select>
            @if (!comptes[art.cle] && art.sourceCompte === 'PROPOSE') { <br><small>proposé d'après la désignation</small> }
            @if (!comptes[art.cle] && art.sourceCompte === 'MEMORISE') { <br><small>retenu lors d'une reprise précédente</small> }
          }</td>
        </tr> } @empty { <tr><td colspan="8" class="vide">Aucun article restant</td></tr> }</tbody>
      </table></div>
      <div class="ligne"><span class="espace"></span>
        <button (click)="integrer()" [disabled]="occupe() || !dateReprise || sansCompte() > 0">Intégrer à l'existant</button></div>
      @if (sansCompte() > 0) { <p class="vide">{{ sansCompte() }} article(s) sans compte : choisissez un compte avant d'intégrer.</p> }
    </div>
  }

  <div class="carte">
    <h3>Reprises effectuées</h3>
    <div class="table-defile"><table class="donnees">
      <thead><tr><th>N°</th><th>Service</th><th>Fichier</th><th>Importé le</th><th>Par</th><th>Statut</th><th>Opération</th><th class="num">Valeur reprise</th><th></th></tr></thead>
      <tbody>@for (r of reprises(); track r.id) { <tr>
        <td>{{ r.id }}</td><td>{{ r.structureCode }}</td><td><a href="" (click)="$event.preventDefault(); telecharger(r)">{{ r.nomFichier }}</a></td>
        <td>{{ r.dateImport | dateFr }}</td><td>{{ r.importePar }}</td>
        <td><span class="badge {{ r.statut === 'INTEGREE' ? 'VALIDE' : 'EN_COURS' }}">{{ r.statut === 'INTEGREE' ? 'Intégrée' : 'À intégrer' }}</span></td>
        <td>@if (r.mouvementId) { <a [routerLink]="['/mouvements', r.mouvementId]">{{ r.mouvementNumero }}</a> · {{ r.nbArticles }} article(s) }</td>
        <td class="num">{{ r.montantTotal | fcfa }}</td>
        <td>@if (r.statut === 'ANALYSE') { <button class="petit secondaire" (click)="reprendre(r.id)">Reprendre</button> }</td>
      </tr> } @empty { <tr><td colspan="9" class="vide">Aucune reprise</td></tr> }</tbody>
    </table></div>
  </div>`,
  styles: [`
    .tableau { border-top: 1px solid var(--gris-300); padding-top: .5rem; margin-top: .5rem; }
    .grille-champs { display: grid; grid-template-columns: repeat(auto-fill, minmax(220px, 1fr)); gap: .5rem; margin: .5rem 0; }
    .kpis > div { display: flex; flex-direction: column; margin-right: 2rem; }
    .anomalies { max-height: 220px; overflow: auto; font-size: .85rem; }
    tr.solde { opacity: .55; }
    select.manquant { border-color: var(--rouge); }
    table.petit { font-size: .8rem; }`]
})
export class ReprisesComponent {
  private api = inject(ApiService);
  private notif = inject(NotificationService);
  ref = inject(ReferentielStore);
  champs = CHAMPS;
  structureId: number | null = null;
  fichier: File | null = null;
  dateReprise = new Date().toISOString().slice(0, 10);
  voirSoldes = false;
  comptes: Record<string, number | null> = {};
  occupe = signal(false);
  reprises = signal<Reprise[]>([]);
  reprise = signal<Reprise | null>(null);
  apercu = signal<ApercuReprise | null>(null);

  constructor() { this.charger(); }

  charger() { this.api.get<Reprise[]>('/reprises').subscribe(r => this.reprises.set(r)); }

  choisir(e: Event) { this.fichier = (e.target as HTMLInputElement).files?.[0] ?? null; }

  importer() {
    if (!this.fichier || !this.structureId) return;
    this.occupe.set(true);
    this.api.upload<Reprise>('/reprises?structureId=' + this.structureId, { fichier: this.fichier }).subscribe({
      next: r => { this.ouvrir(r); this.charger(); }, error: e => { this.occupe.set(false); this.notif.erreur(e); }
    });
  }

  reprendre(id: number) { this.occupe.set(true); this.api.get<Reprise>('/reprises/' + id).subscribe({ next: r => this.ouvrir(r), error: () => this.occupe.set(false) }); }

  private ouvrir(r: Reprise) { this.reprise.set(r); this.apercu.set(null); this.comptes = {}; this.occupe.set(false); }

  invalider() { this.apercu.set(null); }

  private config() {
    const tableaux = (this.reprise()?.tableaux ?? []).filter((t: TableauDetecte) => t.tableau.nature !== 'IGNORER').map((t: TableauDetecte) => ({
      ...t.tableau, colonnes: Object.fromEntries(Object.entries(t.tableau.colonnes).filter(([, v]) => v !== null && v !== undefined))
    }));
    const comptes = Object.fromEntries(Object.entries(this.comptes).filter(([, v]) => v !== null));
    return { dateReprise: this.dateReprise, tableaux, comptes };
  }

  calculer() {
    const r = this.reprise(); if (!r) return;
    this.occupe.set(true);
    this.api.post<ApercuReprise>(`/reprises/${r.id}/apercu`, this.config()).subscribe({
      next: a => { this.apercu.set(a); this.occupe.set(false); }, error: e => { this.occupe.set(false); this.notif.erreur(e); }
    });
  }

  articlesAffiches(): ArticleReprise[] { return (this.apercu()?.articles ?? []).filter(a => this.voirSoldes || a.reste > 0); }

  sansCompte(): number { return (this.apercu()?.articles ?? []).filter(a => a.reste > 0 && !(this.comptes[a.cle] ?? a.compteId)).length; }

  integrer() {
    const r = this.reprise(), a = this.apercu(); if (!r || !a) return;
    if (!confirm(`Intégrer ${a.articles.filter(x => x.reste > 0).length} article(s) à l'existant de ${r.structureCode} ? L'opération est validée immédiatement.`)) return;
    this.occupe.set(true);
    this.api.post<Reprise>(`/reprises/${r.id}/integration`, this.config()).subscribe({
      next: x => {
        this.notif.succes(`Reprise intégrée : ${x.mouvementNumero}, ${x.nbArticles} article(s)`);
        this.reprise.set(null); this.apercu.set(null); this.occupe.set(false); this.charger();
      },
      error: e => { this.occupe.set(false); this.notif.erreur(e); }
    });
  }

  telecharger(r: Reprise) { this.api.telecharger(`/reprises/${r.id}/fichier`); }
}
