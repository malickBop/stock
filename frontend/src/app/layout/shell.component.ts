import { Component, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { LibellePipe } from '../core/format.pipes';
import { ROLES } from '../core/libelles';
import { NotificationService } from '../core/notification.service';
import { ReferentielStore } from '../core/referentiel.store';

interface Entree { lien: string; libelle: string; roles?: string[]; hab?: string | string[]; }
interface Groupe { titre: string; entrees: Entree[]; }

/** Cadre de l'application : en-tête, menu latéral filtré selon les rôles et les habilitations, utilisateur connecté et déconnexion. */
@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, LibellePipe],
  template: `
  <header class="bandeau">
    <button class="menu secondaire petit" (click)="ouvert.set(!ouvert())" aria-label="Menu">☰</button>
    <div class="marque">
      <div><strong>GCM — Gestion de la Comptabilité des Matières</strong>
        <small>Ministère de l'Agriculture, de la Souveraineté alimentaire et de l'Élevage</small></div>
    </div>
    <div class="espace"></div>
    @if (auth.utilisateur(); as u) {
      <div class="profil masquer-mobile">
        <strong>{{ u.nomComplet }}</strong>
        <small>{{ u.roles[0] | lib: roles }} · {{ u.structureCode }}</small>
      </div>
      <a class="bouton-lien secondaire petit" routerLink="/mon-compte">Mot de passe</a>
      <button class="secondaire petit" (click)="auth.deconnecter()">Déconnexion</button>
    }
  </header>
  @if (auth.avertissement(); as secondes) {
    <div class="inactivite" role="alertdialog" aria-live="assertive">
      <strong>Sans activité, vous serez déconnecté dans {{ secondes }} s.</strong>
      <button class="petit" (click)="auth.resterConnecte()">Rester connecté</button>
    </div>
  }
  <div class="corps">
    <nav [class.ouvert]="ouvert()" [hidden]="auth.utilisateur()?.motDePasseAChanger">
      @for (g of groupes; track g.titre) {
        <div class="groupe">{{ g.titre }}</div>
        @for (e of g.entrees; track e.lien) {
          @if (visible(e)) {
            <a [routerLink]="e.lien" routerLinkActive="actif" (click)="ouvert.set(false)">{{ e.libelle }}</a>
          }
        }
      }
    </nav>
    <main><router-outlet /></main>
  </div>
  <div class="notifications">
    @for (n of notif.liste(); track n.id) {
      <div class="notif {{ n.type }}" (click)="notif.fermer(n.id)">
        <strong>{{ n.message }}</strong>
        @for (d of n.details ?? []; track $index) { <div>{{ d }}</div> }
      </div>
    }
  </div>`,
  styles: [`
    :host { display: flex; flex-direction: column; min-height: 100vh; }
    .bandeau { display: flex; align-items: center; gap: 1rem; background: var(--vert-800); color: #fff; padding: .5rem 1rem; position: sticky; top: 0; z-index: 20;
      border-bottom: 3px solid var(--or); }
    .marque { display: flex; align-items: center; gap: .75rem; } .marque small, .profil small { display: block; font-size: .72rem; opacity: .85; }
    .profil { text-align: right; } .menu { display: none; }
    .bouton-lien { display: inline-flex; align-items: center; text-decoration: none; padding: .3rem .6rem; border-radius: var(--rayon); background: #fff; color: var(--vert-800); font-size: .8rem; }
    .inactivite { position: fixed; top: 4.5rem; left: 50%; transform: translateX(-50%); z-index: 50; display: flex; align-items: center; gap: 1rem;
      background: #fff3e0; color: var(--gris-900); border: 2px solid var(--orange); border-radius: var(--rayon); padding: .75rem 1rem; box-shadow: var(--ombre); }
    .corps { display: flex; flex: 1; }
    nav { width: 250px; background: #fff; border-right: 1px solid var(--gris-300); padding: .5rem 0; flex-shrink: 0; overflow-y: auto; height: calc(100vh - 56px); position: sticky; top: 56px; }
    nav .groupe { font-size: .7rem; text-transform: uppercase; letter-spacing: .06em; color: var(--gris-600); padding: .8rem 1rem .3rem; font-weight: 700; }
    nav a { display: block; padding: .45rem 1rem .45rem 1.25rem; color: var(--gris-900); text-decoration: none; border-left: 3px solid transparent; }
    nav a:hover { background: var(--vert-50); } nav a.actif { background: var(--vert-100); border-left-color: var(--vert-700); color: var(--vert-800); font-weight: 600; }
    main { flex: 1; padding: 1.25rem; min-width: 0; }
    .notifications { position: fixed; right: 1rem; bottom: 1rem; display: flex; flex-direction: column; gap: .5rem; z-index: 100; max-width: 420px; }
    .notif { padding: .75rem 1rem; border-radius: var(--rayon); box-shadow: 0 2px 8px rgba(0,0,0,.2); cursor: pointer; font-size: .85rem; background: #fff; border-left: 5px solid; }
    .notif.succes { border-color: var(--vert-700); } .notif.erreur { border-color: var(--rouge); } .notif.alerte { border-color: var(--orange); }
    @media (max-width: 900px) {
      .menu { display: inline-flex; color: var(--vert-800); }
      nav { position: fixed; left: -260px; top: 56px; z-index: 30; transition: left .2s; box-shadow: var(--ombre); } nav.ouvert { left: 0; }
      .marque small { display: none; }
    }`]
})
export class ShellComponent {
  auth = inject(AuthService);
  notif = inject(NotificationService);
  roles = ROLES;
  ouvert = signal(false);

  groupes: Groupe[] = [
    { titre: 'Pilotage', entrees: [{ lien: '/tableau-de-bord', libelle: 'Tableau de bord' }, { lien: '/circuits', libelle: 'Circuits de validation', hab: 'VOIR_CIRCUITS' }] },
    {
      titre: 'Opérations', entrees: [
        { lien: '/operations/entrees', libelle: 'Opérations d\'entrée', hab: 'VOIR_ENTREES' }, { lien: '/operations/internes', libelle: 'Mouvements internes', hab: 'VOIR_INTERNES' },
        { lien: '/operations/sorties', libelle: 'Opérations de sortie', hab: 'VOIR_SORTIES' },
        { lien: '/sorties-provisoires', libelle: 'Sorties provisoires en cours', hab: 'VOIR_SORTIES' }, { lien: '/autres', libelle: 'Autres opérations', hab: ['VOIR_RECENSEMENTS', 'VOIR_REFORMES', 'VOIR_CERTIFICATS', 'VOIR_IMMEUBLES'] },
        { lien: '/existant', libelle: 'Existant (biens)', hab: 'VOIR_EXISTANT' }
      ]
    },
    {
      titre: 'États', entrees: [
        { lien: '/etats/livre-journal', libelle: 'Livre-journal et balance', hab: 'ETAT_LIVRE_JOURNAL' }, { lien: '/etats/modeles', libelle: 'Modèles réglementaires' },
        { lien: '/etats/redditions', libelle: 'Reddition des comptes', hab: 'ETAT_REDDITION' },
        { lien: '/reprises', libelle: 'Reprise des états antérieurs', roles: ['COMPTABLE_PRINCIPAL', 'COMPTABLE_SECONDAIRE', 'ADMIN'], hab: 'ETAT_REPRISE' }
      ]
    },
    {
      titre: 'Administration', entrees: [
        { lien: '/referentiels/structures', libelle: 'Référentiels' },
        { lien: '/referentiels/utilisateurs', libelle: 'Utilisateurs', roles: ['ADMIN'] },
        { lien: '/referentiels/habilitations', libelle: 'Habilitations par profil', roles: ['ADMIN'] }
      ]
    }
  ];

  visible(e: Entree): boolean {
    const habs = e.hab === undefined ? [] : ([] as string[]).concat(e.hab);
    return (!e.roles || this.auth.a(...e.roles)) && (!habs.length || habs.some(h => this.auth.peut(h)));
  }

  constructor() {
    // Référentiels chargés après le changement du mot de passe initial (refusés par le serveur avant).
    if (!this.auth.utilisateur()?.motDePasseAChanger) inject(ReferentielStore).charger();
  }
}
