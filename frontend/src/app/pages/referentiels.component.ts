import { Component, effect, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { DateFrPipe, FcfaPipe, LibellePipe } from '../core/format.pipes';
import { FONCTIONS, ROLES, ROLES_COMMISSION } from '../core/libelles';
import { Commission, Compte, MatriceHabilitations, Seuil, Structure, Utilisateur } from '../core/models';
import { NotificationService } from '../core/notification.service';
import { ReferentielStore } from '../core/referentiel.store';
import { ListePaginee, PaginationComponent, RechercheComponent } from '../core/pagination.component';

@Component({
  selector: 'app-referentiels',
  standalone: true,
  imports: [FormsModule, RouterLink, FcfaPipe, DateFrPipe, LibellePipe, PaginationComponent, RechercheComponent],
  template: `
  <h1>Référentiels et administration</h1>
  <div class="onglets">
    @for (o of onglets; track o[0]) { @if (!reserveAdmin.includes(o[0]) || admin) {
      <a [routerLink]="['/referentiels', o[0]]" [class.actif]="onglet() === o[0]">{{ o[1] }}</a> } }
  </div>
  @switch (onglet()) {
    @case ('structures') {
      @if (admin) {
        @if (st) { <div class="carte"><h3>{{ st.id ? 'Modifier le service ' + st.code : 'Nouveau service' }}</h3><div class="ligne">
          <label class="champ">Code <input name="stc" [(ngModel)]="st.code" placeholder="STR-027" [disabled]="!!st.id"></label>
          <label class="champ">Libellé <input name="stl" [(ngModel)]="st.libelle"></label>
          <label class="champ">Sigle <input name="sts" [(ngModel)]="st.sigle"></label>
          <label class="champ">Type <select name="stt" [(ngModel)]="st.typeService"><option value="CENTRAL">Service central (visa CBM)</option><option value="DECONCENTRE">Service déconcentré (visa CRF)</option></select></label>
          <label class="champ">Rattachement <select name="stp" [(ngModel)]="st.parentId"><option [ngValue]="null">— Structure principale du ministère —</option>
            @for (p of ref.structures(); track p.id) { @if (p.id !== st.id) { <option [ngValue]="p.id">{{ p.code }} — {{ p.sigle || p.libelle }}</option> } }</select></label>
          <label class="champ">Région <input name="str" [(ngModel)]="st.region"></label>
          <label class="champ">Département <input name="std" [(ngModel)]="st.departement"></label>
          <label class="champ">Actif <input type="checkbox" name="sta" [(ngModel)]="st.active"></label></div>
          <div class="ligne"><button (click)="enregistrerStructure()" [disabled]="!st.code || !st.libelle">Enregistrer</button><button class="secondaire" (click)="st = null">Annuler</button></div></div>
        } @else { <div class="ligne" style="margin-bottom:.5rem"><span class="espace"></span><button (click)="st = {active: true, typeService: 'CENTRAL', parentId: null}">+ Nouveau service</button></div> }
      }
      <div class="table-defile"><table class="donnees"><thead><tr><th>Code</th><th>Libellé</th><th>Sigle</th><th>Type</th><th>Rattachement</th><th>Région</th><th>Département</th><th>Actif</th>@if (admin) { <th></th> }</tr></thead>
        <tbody>@for (s of ref.structures(); track s.id) { <tr><td>{{ s.code }}</td><td>{{ s.libelle }}</td><td>{{ s.sigle }}</td><td>{{ s.typeService === 'DECONCENTRE' ? 'Déconcentré' : 'Central' }}</td>
          <td>{{ s.parentCode }}</td><td>{{ s.region }}</td><td>{{ s.departement }}</td><td>{{ s.active ? 'Oui' : 'Non' }}</td>
          @if (admin) { <td><button class="petit" (click)="editerStructure(s)">Modifier</button> <button class="petit danger" (click)="supprimerStructure(s)">Supprimer</button></td> }</tr> }</tbody></table></div>
    }
    @case ('acteurs') {
      @if (admin) { <div class="carte ligne">
        <label class="champ">Nom <input [(ngModel)]="f.nom"></label><label class="champ">Prénom <input [(ngModel)]="f.prenom"></label>
        <label class="champ">Matricule <input [(ngModel)]="f.matricule"></label><label class="champ">Titre <input [(ngModel)]="f.titre"></label>
        <button (click)="creerActeur()" [disabled]="!f.nom">Ajouter l'acteur</button></div> }
      <div class="ligne" style="margin-bottom:.5rem"><app-recherche [liste]="acts" indication="Nom, matricule, titre, fonction" /></div>
      <div class="table-defile"><table class="donnees"><thead><tr><th>Acteur</th><th>Matricule</th><th>Fonctions en cours</th><th></th></tr></thead>
        <tbody>@for (a of acts.elements(); track a.id) { <tr><td><strong>{{ a.nomComplet }}</strong><br><small>{{ a.titre }}</small></td><td>{{ a.matricule }}</td>
          <td>@for (fn of a.fonctions; track fn.id) { @if (fn.actif) { <div>{{ fn.fonction | lib: fonctions }} — {{ fn.structureCode }} <small>{{ fn.referenceActe }}</small>
            @if (admin) { <button class="petit secondaire" (click)="finFonction(fn.id)">fin</button> }</div> } }</td>
          <td>@if (admin) { <button class="petit" (click)="n = {acteurId: a.id, fonction: 'COMPTABLE_PRINCIPAL', structureId: ref.structures()[0].id, dateNomination: aujourdhui}">Nommer</button> }</td></tr> }</tbody></table></div>
      <app-pagination [total]="acts.filtrees().length" [taille]="acts.taille" [(page)]="acts.page" />
      @if (n) { <div class="modale-fond" (click)="n = null"><div class="modale" (click)="$event.stopPropagation()"><h2>Nomination</h2>
        <label class="champ">Fonction <select [(ngModel)]="n.fonction">@for (k of fonctionsK; track k) { <option [value]="k">{{ k | lib: fonctions }}</option> }</select></label>
        <label class="champ">Structure <select [(ngModel)]="n.structureId">@for (s of ref.structures(); track s.id) { <option [ngValue]="s.id">{{ s.code }} — {{ s.sigle || s.libelle }}</option> }</select></label>
        <label class="champ">Acte de nomination <input [(ngModel)]="n.referenceActe"></label>
        <label class="champ">Date <input type="date" [(ngModel)]="n.dateNomination"></label>
        <p class="sous-titre">Le cumul des fonctions d'ordonnateur et de comptable est bloqué ; un lien de parenté déclaré génère une alerte.</p>
        <div class="ligne"><span class="espace"></span><button class="secondaire" (click)="n = null">Annuler</button><button (click)="nommer()">Valider</button></div></div></div> }
    }
    @case ('commissions') {
      @for (c of commissions(); track c.id) {
        <div class="carte"><div class="ligne"><h3>{{ c.structureCode }} — exercice {{ c.exercice }}</h3>
          <span class="badge {{ c.complete ? 'VALIDE' : 'CRITIQUE' }}">{{ c.complete ? 'Complète' : 'Incomplète' }}</span><small>{{ c.dateDecision | dateFr }}</small>
            @if (c.decisionNomFichier) { <a href="" (click)="$event.preventDefault(); voirDecision(c)">Décision : {{ c.decisionNomFichier }}</a> } @else { <small>Décision de nomination non jointe</small> }</div>
          @for (m of c.membres; track m.id) { <div>{{ m.roleCommission | lib: rolesCommission }} : {{ m.nomComplet }}</div> }
          @if (gestionCommission) { <button [class]="c.complete ? 'secondaire petit' : 'petit'" (click)="reconstituer(c)">{{ c.complete ? 'Modifier la composition' : 'Reconstituer avec 3 membres' }}</button> }</div>
      } @empty { <div class="vide">Aucune commission</div> }
      @if (gestionCommission) { <div class="carte" id="form-commission"><h3>Constituer la commission annuelle (3 membres : président, comptable des matières, personne ressource)</h3>
        <div class="ligne"><label class="champ">Structure <select [(ngModel)]="c.structureId" (ngModelChange)="proposerPresident(true)">@for (s of ref.structures(); track s.id) { <option [ngValue]="s.id">{{ s.code }}</option> }</select></label>
          <label class="champ">Décision de nomination (PDF, JPEG, PNG) <input id="fichier-decision" type="file" accept=".pdf,.jpg,.jpeg,.png" (change)="choisirDecision($event)"></label><label class="champ">Date <input type="date" [(ngModel)]="c.dateDecision"></label></div>
        <div class="ligne">@for (m of c.membres; track $index; let i = $index) {
          <label class="champ">{{ m.roleCommission | lib: rolesCommission }} <select [(ngModel)]="m.acteurId">@for (a of ref.acteurs(); track a.id) { <option [ngValue]="a.id">{{ a.nomComplet }}</option> }</select></label> }</div>
        <button (click)="enregistrerCommission()">Enregistrer</button></div> }
    }
    @case ('comptes') {
      @if (admin) {
        @if (cp) { <div class="carte"><h3>{{ cp.id ? 'Modifier le compte ' + cp.numeroComplet : 'Nouveau compte' }}</h3><div class="ligne">
          <label class="champ">Groupe <select name="cpg" [(ngModel)]="cp.groupe"><option [ngValue]="1">1 — Matériel et mobilier (2x)</option><option [ngValue]="2">2 — Matières consommables (3x)</option></select></label>
          <label class="champ">Principal <input name="cpp" [(ngModel)]="cp.comptePrincipal" maxlength="2" placeholder="24" style="width:70px"></label>
          <label class="champ">Secondaire <input name="cps" [(ngModel)]="cp.compteSecondaire" maxlength="3" placeholder="241" style="width:80px"></label>
          <label class="champ">Divisionnaire <input name="cpd" [(ngModel)]="cp.compteDivisionnaire" maxlength="4" placeholder="2411" style="width:90px"></label>
          <label class="champ">Sous-compte <input name="cpsc" [(ngModel)]="cp.sousCompte" maxlength="4" placeholder="0001" style="width:90px"></label>
          <label class="champ">Libellé <input name="cpl" [(ngModel)]="cp.libelle"></label>
          <label class="champ">Unité <input name="cpu" [(ngModel)]="cp.natureUnite" placeholder="Unité"></label>
          <label class="champ">Actif <input type="checkbox" name="cpa" [(ngModel)]="cp.actif"></label></div>
          <div class="ligne"><button (click)="enregistrerCompte()" [disabled]="!cp.libelle || !cp.comptePrincipal || !cp.compteSecondaire || !cp.compteDivisionnaire || !cp.sousCompte">Enregistrer</button>
            <button class="secondaire" (click)="cp = null">Annuler</button></div></div>
        } @else { <div class="ligne" style="margin-bottom:.5rem"><span class="espace"></span><button (click)="cp = {groupe: 1, actif: true}">+ Nouveau compte</button></div> }
      }
      <div class="ligne" style="margin-bottom:.5rem"><app-recherche [liste]="cpts" indication="Numéro, libellé, unité" /></div>
      <div class="table-defile"><table class="donnees"><thead><tr><th>Numéro</th><th>Groupe</th><th>Libellé</th><th>Unité</th>@if (admin) { <th>Actif</th><th></th> }</tr></thead>
        <tbody>@for (c of cpts.elements(); track c.id) { <tr><td>{{ c.numeroComplet }}</td><td>{{ c.groupe }}</td><td>{{ c.libelle }}</td><td>{{ c.natureUnite }}</td>
          @if (admin) { <td>{{ c.actif ? 'Oui' : 'Non' }}</td><td><button class="petit" (click)="editerCompte(c)">Modifier</button> <button class="petit danger" (click)="supprimerCompte(c)">Supprimer</button></td> }</tr> }</tbody></table></div>
      <app-pagination [total]="cpts.filtrees().length" [taille]="cpts.taille" [(page)]="cpts.page" />
    }
    @case ('seuils') {
      <table class="donnees"><thead><tr><th>Seuil</th><th>Service</th><th class="num">Montant</th><th>Référence</th><th></th></tr></thead>
        <tbody>@for (s of seuils(); track s.id) { <tr><td>{{ s.libelle }}</td><td>{{ s.typeService }}</td>
          <td class="num">@if (admin) { <input type="number" [(ngModel)]="s.montant" style="width:130px"> } @else { {{ s.montant | fcfa }} }</td><td>{{ s.referenceTexte }}</td>
          <td>@if (admin) { <button class="petit" (click)="majSeuil(s)">Enregistrer</button> }</td></tr> }</tbody></table>
      <h2>Exercices</h2>
      <table class="donnees"><thead><tr><th>Année</th><th>Statut</th><th>Échéance reddition</th><th></th></tr></thead>
        <tbody>@for (e of ref.exercices(); track e.id) { <tr><td>{{ e.annee }}</td><td><span class="badge {{ e.statut }}">{{ e.statut }}</span></td><td>{{ e.echeanceReddition | dateFr }}</td>
          <td>@if (admin && e.statut !== 'CLOTURE') { <button class="petit danger" (click)="cloturer(e.annee)">Clôturer</button> }</td></tr> }</tbody></table>
      @if (admin) { <div class="ligne" style="margin-top:.5rem"><input type="number" [(ngModel)]="nouvelExercice" style="width:100px"><button (click)="ouvrirExercice()">Ouvrir l'exercice</button></div> }
    }
    @case ('habilitations') { @if (!admin) { <p class="carte">Réservé à l'administrateur fonctionnel.</p> } @else { @if (matrice(); as m) {
      <p class="sous-titre">Décochez une case pour désactiver une opération, un état ou un modèle réglementaire pour un profil. Une case cochée ne donne jamais
        plus de droits que ceux prévus par les règles de gestion (séparation des fonctions, circuit de validation). Un utilisateur qui a plusieurs profils
        garde la fonctionnalité si l'un d'eux la conserve. L'administrateur garde toujours tout.</p>
      <div class="ligne" style="margin-bottom:.5rem"><span class="espace"></span>
        <button class="secondaire" (click)="chargerMatrice()">Annuler les modifications</button><button (click)="enregistrerHabilitations()">Enregistrer</button></div>
      <div class="table-defile"><table class="donnees habilitations"><thead><tr><th>Fonctionnalité</th>
        @for (r of m.roles; track r) { <th class="centre">{{ r | lib: roles }}</th> }</tr></thead>
        <tbody>@for (f of m.fonctionnalites; track f.code; let i = $index) {
          @if (i === 0 || m.fonctionnalites[i - 1].groupe !== f.groupe) { <tr class="groupe-hab"><td [attr.colspan]="m.roles.length + 1">{{ f.groupe }}</td></tr> }
          <tr><td>{{ f.libelle }}</td>
            @for (r of m.roles; track r) { <td class="centre"><input type="checkbox" [attr.aria-label]="f.libelle + ' — ' + (r | lib: roles)"
              [checked]="!retires.has(r + '|' + f.code)" (change)="basculer(r, f.code)"></td> }</tr>
        }</tbody></table></div>
    } } }
    @case ('utilisateurs') { @if (!admin) { <p class="carte">Réservé à l'administrateur fonctionnel.</p> } @else {
      <div class="ligne" style="margin-bottom:.5rem"><span class="espace"></span><button (click)="u = {roles: ['CONSULTATION'], actif: true, structureId: ref.structures()[0].id}">Nouvel utilisateur</button></div>
      <div class="ligne" style="margin-bottom:.5rem"><app-recherche [liste]="utils" indication="Identifiant, nom, structure, rôle" /></div>
      <table class="donnees"><thead><tr><th>Identifiant</th><th>Nom</th><th>Structure</th><th>Rôles</th><th>Actif</th><th>Dernière connexion</th><th></th></tr></thead>
        <tbody>@for (x of utils.elements(); track x.id) { <tr><td>{{ x.login }}</td><td>{{ x.nomComplet }}</td><td>{{ x.structureCode }}</td>
          <td>@for (r of x.roles; track r) { <span class="badge">{{ r | lib: roles }}</span> }</td><td>{{ x.actif ? 'Oui' : 'Non' }}</td><td>{{ x.derniereConnexion | dateFr: true }}</td>
          <td><button class="petit secondaire" (click)="editer(x)">Modifier</button></td></tr> }</tbody></table>
      <app-pagination [total]="utils.filtrees().length" [taille]="utils.taille" [(page)]="utils.page" />
      @if (u) { <div class="modale-fond" (click)="u = null"><div class="modale" (click)="$event.stopPropagation()"><h2>{{ u.id ? 'Modifier' : 'Créer' }} un utilisateur</h2>
        <label class="champ">Identifiant <input [(ngModel)]="u.login" [readonly]="!!u.id"></label><label class="champ">Nom complet <input [(ngModel)]="u.nomComplet"></label>
        <label class="champ">Courriel <input [(ngModel)]="u.email"></label>
        <label class="champ">Structure (périmètre hiérarchique) <select [(ngModel)]="u.structureId">@for (s of ref.structures(); track s.id) { <option [ngValue]="s.id">{{ s.code }} — {{ s.sigle || s.libelle }}</option> }</select></label>
        <label class="champ">Acteur rattaché <select [(ngModel)]="u.acteurId"><option [ngValue]="null">—</option>@for (a of ref.acteurs(); track a.id) { <option [ngValue]="a.id">{{ a.nomComplet }}</option> }</select></label>
        <label class="champ">Rôles <select multiple size="6" [(ngModel)]="u.roles">@for (r of rolesK; track r) { <option [value]="r">{{ r | lib: roles }}</option> }</select></label>
        <label class="champ">{{ u.id ? 'Nouveau mot de passe (facultatif)' : 'Mot de passe initial' }} <input type="password" [(ngModel)]="u.motDePasse"></label>
        <label><input type="checkbox" [(ngModel)]="u.actif"> Compte actif</label>
        <div class="ligne"><span class="espace"></span><button class="secondaire" (click)="u = null">Annuler</button><button (click)="enregistrerUtilisateur()">Enregistrer</button></div></div></div> }
    } }
  }`,
  styles: [`.habilitations th.centre { font-size: .72rem; min-width: 90px; } .centre { text-align: center; }
    .groupe-hab td { background: var(--vert-50); font-weight: 700; color: var(--vert-800); }`]
})
export class ReferentielsComponent {
  private api = inject(ApiService);
  private notif = inject(NotificationService);
  ref = inject(ReferentielStore);
  admin = inject(AuthService).a('ADMIN');
  gestionCommission = inject(AuthService).a('ADMIN', 'ORDONNATEUR_PRINCIPAL', 'ORDONNATEUR_DELEGUE', 'ORDONNATEUR_SECONDAIRE');
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  st: any = null;
  onglet = input.required<string>();
  onglets = [['structures', 'Structures'], ['acteurs', 'Acteurs et nominations'], ['commissions', 'Commissions de réception'], ['comptes', 'Nomenclature des comptes'],
    ['seuils', 'Seuils et exercices'], ['utilisateurs', 'Utilisateurs'], ['habilitations', 'Habilitations par profil']];
  reserveAdmin = ['utilisateurs', 'habilitations'];
  matrice = signal<MatriceHabilitations | null>(null);
  retires = new Set<string>();
  fonctions = FONCTIONS; fonctionsK = Object.keys(FONCTIONS); roles = ROLES; rolesK = Object.keys(ROLES);
  aujourdhui = new Date().toISOString().slice(0, 10);
  commissions = signal<Commission[]>([]);
  seuils = signal<Seuil[]>([]);
  comptes = signal<Compte[]>([]);
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  cp: any = null;
  utilisateurs = signal<Utilisateur[]>([]);
  acts = new ListePaginee(this.ref.acteurs, a => [a.nomComplet, a.matricule, a.titre, ...a.fonctions.filter(f => f.actif).flatMap(f => [FONCTIONS[f.fonction], f.structureCode])]);
  cpts = new ListePaginee(() => this.admin ? this.comptes() : this.ref.comptes(), c => [c.numeroComplet, c.libelle, c.natureUnite, 'groupe ' + c.groupe]);
  utils = new ListePaginee(this.utilisateurs, u => [u.login, u.nomComplet, u.structureCode, u.structureLibelle, ...u.roles.map(r => ROLES[r] ?? r)]);
  rolesCommission = ROLES_COMMISSION;
  nouvelExercice = new Date().getFullYear() + 1;
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  f: any = {}; n: any = null; u: any = null;
  decision: File | null = null;
  c = { structureId: null as number | null, referenceDecision: '', dateDecision: this.aujourdhui,
    membres: ['PRESIDENT', 'COMPTABLE_MATIERES', 'PERSONNE_RESSOURCE'].map(r => ({ roleCommission: r, acteurId: null as number | null })) };

  constructor() { effect(() => this.charger(this.onglet())); }

  charger(o: string) {
    if (o === 'commissions') this.api.get<Commission[]>('/referentiels/commissions').subscribe(c => this.commissions.set(c));
    if (o === 'comptes' && this.admin) this.api.get<Compte[]>('/referentiels/comptes', { inactifs: true }).subscribe(c => this.comptes.set(c));
    if (o === 'seuils') this.api.get<Seuil[]>('/referentiels/seuils').subscribe(s => this.seuils.set(s));
    if (o === 'habilitations' && this.admin) this.chargerMatrice();
    if (o === 'utilisateurs' && this.admin) this.api.get<Utilisateur[]>('/admin/utilisateurs').subscribe(u => this.utilisateurs.set(u));
  }
  private ok(msg: string) { this.notif.succes(msg); this.ref.charger(true); this.charger(this.onglet()); }
  creerActeur() { this.api.post('/referentiels/acteurs', this.f).subscribe(() => { this.f = {}; this.ok('Acteur ajouté'); }); }
  nommer() {
    this.api.post<{ alertes?: string[] }>('/referentiels/acteurs/' + this.n.acteurId + '/nominations', this.n).subscribe(r => {
      (r?.alertes ?? []).forEach(a => this.notif.alerte(a));
      this.n = null; this.ok('Nomination enregistrée');
    });
  }
  finFonction(id: number) { this.api.delete('/referentiels/nominations/' + id).subscribe(() => this.ok('Fonction clôturée')); }
  reconstituer(c: Commission) {
    this.c = { structureId: c.structureId, referenceDecision: c.referenceDecision ?? '', dateDecision: c.dateDecision ?? this.aujourdhui,
      membres: this.c.membres.map(m => ({ ...m, acteurId: c.membres.find(x => x.roleCommission === m.roleCommission)?.acteurId ?? null })) };
    this.proposerPresident();
    this.oublierDecision();
    document.getElementById('form-commission')?.scrollIntoView({ behavior: 'smooth' });
  }
  /** La commission est présidée par l'ordonnateur délégué ou secondaire du service : même acteur, même compte. */
  proposerPresident(changementDeService = false) {
    const president = this.c.membres.find(m => m.roleCommission === 'PRESIDENT');
    if (!president || (president.acteurId != null && !changementDeService)) return;
    const ordonnateur = this.ref.acteurs().find(a => a.fonctions.some(f => f.actif && f.structureId === this.c.structureId
      && (f.fonction === 'ORDONNATEUR_DELEGUE' || f.fonction === 'ORDONNATEUR_SECONDAIRE')));
    president.acteurId = ordonnateur?.id ?? null;
  }
  /** Un scan choisi pour une commission ne doit jamais être joint à une autre. */
  private oublierDecision() {
    this.decision = null;
    const champ = document.getElementById('fichier-decision') as HTMLInputElement | null;
    if (champ) champ.value = '';
  }
  choisirDecision(e: Event) { this.decision = (e.target as HTMLInputElement).files?.[0] ?? null; }
  voirDecision(c: Commission) { this.api.telecharger('/referentiels/commissions/' + c.id + '/decision'); }
  enregistrerCommission() {
    const commission = new Blob([JSON.stringify(this.c)], { type: 'application/json' });
    this.api.upload('/referentiels/commissions', { commission, fichier: this.decision })
      .subscribe(() => { this.oublierDecision(); this.ok('Commission enregistrée'); });
  }
  majSeuil(s: Seuil) { this.api.put('/referentiels/seuils/' + s.id, { montant: s.montant }).subscribe(() => this.ok('Seuil mis à jour')); }
  cloturer(annee: number) {
    if (confirm(`Clôturer l'exercice ${annee} ? Plus aucune opération ne pourra y être enregistrée.`))
      this.api.post('/exercices/' + annee + '/cloture').subscribe(() => this.ok('Exercice clôturé'));
  }
  ouvrirExercice() { this.api.post('/referentiels/exercices/' + this.nouvelExercice).subscribe(() => this.ok('Exercice ouvert')); }
  editerStructure(s: Structure) { this.st = { ...s }; }
  enregistrerStructure() {
    const r = this.st.id ? this.api.put('/referentiels/structures/' + this.st.id, this.st) : this.api.post('/referentiels/structures', this.st);
    r.subscribe(() => { this.st = null; this.ok('Service enregistré'); });
  }
  supprimerStructure(s: Structure) {
    if (confirm(`Supprimer le service ${s.code} — ${s.libelle} ?`))
      this.api.delete('/referentiels/structures/' + s.id).subscribe(() => this.ok('Service supprimé'));
  }
  editerCompte(c: Compte) { this.cp = { ...c }; }
  enregistrerCompte() {
    const r = this.cp.id ? this.api.put('/referentiels/comptes/' + this.cp.id, this.cp) : this.api.post('/referentiels/comptes', this.cp);
    r.subscribe(() => { this.cp = null; this.ok('Compte enregistré'); });
  }
  supprimerCompte(c: Compte) {
    if (confirm(`Supprimer le compte ${c.numeroComplet} — ${c.libelle} ?`))
      this.api.delete('/referentiels/comptes/' + c.id).subscribe(() => this.ok('Compte supprimé'));
  }
  chargerMatrice() {
    this.api.get<MatriceHabilitations>('/habilitations').subscribe(m => {
      this.retires = new Set(m.retraits.map(r => r.role + '|' + r.fonctionnalite));
      this.matrice.set(m);
    });
  }
  basculer(role: string, code: string) {
    const cle = role + '|' + code;
    if (!this.retires.delete(cle)) this.retires.add(cle);
  }
  enregistrerHabilitations() {
    const retraits = [...this.retires].map(c => { const [role, fonctionnalite] = c.split('|'); return { role, fonctionnalite }; });
    this.api.put<MatriceHabilitations>('/habilitations', retraits).subscribe(() => { this.notif.succes('Habilitations enregistrées'); this.chargerMatrice(); });
  }
  editer(x: Utilisateur) { this.u = { ...x, motDePasse: '' }; }
  enregistrerUtilisateur() {
    const corps = { ...this.u, motDePasse: this.u.motDePasse || null };
    const r = this.u.id ? this.api.put('/admin/utilisateurs/' + this.u.id, corps) : this.api.post('/admin/utilisateurs', corps);
    r.subscribe(() => { this.u = null; this.ok('Utilisateur enregistré'); });
  }
}
