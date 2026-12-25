import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { DestroyRef, Injectable, NgZone, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Observable, catchError, map, of, tap, throwError } from 'rxjs';
import { ApiService } from './api.service';
import { Utilisateur } from './models';
import { NotificationService } from './notification.service';

const CLE = 'gcm.session';
const CLE_ACTIVITE = 'gcm.activite';
/** Avertissement affiché avant la déconnexion pour inactivité. */
const AVERTISSEMENT_MS = 60_000;
/** Le jeton (30 min) est renouvelé quand il lui reste moins de 10 minutes et que l'agent est actif. */
const RENOUVELLEMENT_MS = 10 * 60_000;
const EVENEMENTS_ACTIVITE = ['mousedown', 'mousemove', 'keydown', 'wheel', 'scroll', 'touchstart'];

export type RaisonDeconnexion = 'inactivite' | 'session';

interface Session { token: string; expiration: string; utilisateur: Utilisateur; inactiviteMinutes?: number; }

/**
 * Session de l'utilisateur, limitée à l'onglet (sessionStorage) : fermer le navigateur déconnecte.
 * Surveille l'inactivité (y compris après une mise en veille : l'écoulement du temps est recalculé au réveil),
 * renouvelle le jeton de courte durée tant que l'agent travaille et ferme la session côté serveur à la déconnexion.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private api = inject(ApiService);
  private http = inject(HttpClient);
  private router = inject(Router);
  private zone = inject(NgZone);
  private session = signal<Session | null>(this.restaurer());
  private derniereActivite = Number(sessionStorage.getItem(CLE_ACTIVITE)) || Date.now();
  private derniereEcriture = 0;
  private renouvellementEnCours = false;

  readonly utilisateur = computed(() => this.session()?.utilisateur ?? null);
  readonly connecte = computed(() => !!this.session());
  /** Opérations, états et modèles que l'administrateur n'a pas désactivés pour le profil de l'utilisateur. */
  readonly habilitations = signal<ReadonlySet<string> | null>(null);
  /** Secondes restantes avant la déconnexion pour inactivité, pendant la dernière minute ; sinon null. */
  readonly avertissement = signal<number | null>(null);

  constructor() {
    localStorage.removeItem(CLE);
    const activite = () => this.activite();
    const reveil = () => { if (document.visibilityState === 'visible') this.verifier(); };
    let minuterie: ReturnType<typeof setInterval> | undefined;
    this.zone.runOutsideAngular(() => {
      EVENEMENTS_ACTIVITE.forEach(e => window.addEventListener(e, activite, { passive: true, capture: true }));
      document.addEventListener('visibilitychange', reveil);
      minuterie = setInterval(() => this.verifier(), 1000);
    });
    inject(DestroyRef).onDestroy(() => {
      clearInterval(minuterie);
      EVENEMENTS_ACTIVITE.forEach(e => window.removeEventListener(e, activite, { capture: true }));
      document.removeEventListener('visibilitychange', reveil);
    });
  }

  get token(): string | null { return this.session()?.token ?? null; }

  connecter(login: string, motDePasse: string) {
    return this.api.post<Session>('/auth/login', { login, motDePasse }).pipe(tap(s => {
      this.derniereActivite = Date.now();
      this.enregistrer(s);
    }));
  }

  /** Change le mot de passe ; le serveur ferme les autres sessions et renvoie un nouveau jeton pour ce poste. */
  changerMotDePasse(ancien: string, nouveau: string) {
    return this.api.post<Session>('/auth/mot-de-passe', { ancien, nouveau }).pipe(tap(s => this.enregistrer(s)));
  }

  /**
   * Déconnecte cet onglet. Une déconnexion demandée par l'agent invalide aussi côté serveur tous ses jetons (autres postes compris) ;
   * une déconnexion automatique (inactivité, session expirée) ne ferme que cet onglet, pour ne pas couper un autre onglet actif.
   */
  deconnecter(raison?: RaisonDeconnexion): void {
    const s = this.session();
    sessionStorage.removeItem(CLE);
    sessionStorage.removeItem(CLE_ACTIVITE);
    this.session.set(null);
    this.habilitations.set(null);
    this.avertissement.set(null);
    if (s && !raison) this.http.post('/api/auth/deconnexion', {}, { headers: { Authorization: `Bearer ${s.token}` } }).subscribe({ error: () => undefined });
    this.router.navigate(['/connexion'], raison ? { queryParams: { raison } } : undefined);
  }

  /** « Rester connecté » : une action explicite de l'agent compte comme une activité. */
  resterConnecte(): void { this.activite(); }

  /** Durée d'inactivité (minutes) au-delà de laquelle la session est fermée. */
  get inactiviteMinutes(): number { return this.session()?.inactiviteMinutes ?? 15; }

  private activite(): void {
    if (!this.session()) return;
    const maintenant = Date.now();
    // Au réveil d'une veille, le premier geste ne doit pas prolonger une session déjà expirée.
    if (maintenant - this.derniereActivite >= this.inactiviteMinutes * 60_000) { this.verifier(); return; }
    this.derniereActivite = maintenant;
    if (maintenant - this.derniereEcriture > 5000) {
      this.derniereEcriture = maintenant;
      sessionStorage.setItem(CLE_ACTIVITE, String(maintenant));
    }
    if (this.avertissement() !== null) this.zone.run(() => this.avertissement.set(null));
  }

  private verifier(): void {
    const s = this.session();
    if (!s) return;
    const maintenant = Date.now();
    const restant = this.inactiviteMinutes * 60_000 - (maintenant - this.derniereActivite);
    if (restant <= 0) { this.zone.run(() => this.deconnecter('inactivite')); return; }
    const avertissement = restant <= AVERTISSEMENT_MS ? Math.ceil(restant / 1000) : null;
    if (avertissement !== this.avertissement()) this.zone.run(() => this.avertissement.set(avertissement));
    const validite = new Date(s.expiration).getTime() - maintenant;
    if (validite <= 0) { this.zone.run(() => this.deconnecter('session')); return; }
    // Renouvellement tant que l'avertissement n'est pas affiché, ou si l'agent a agi dans la dernière minute
    // (cas d'un délai d'inactivité d'une minute, où l'avertissement est permanent).
    const actif = avertissement === null || maintenant - this.derniereActivite < AVERTISSEMENT_MS;
    if (validite < RENOUVELLEMENT_MS && actif && !this.renouvellementEnCours) {
      this.renouvellementEnCours = true;
      this.zone.run(() => this.api.post<Session>('/auth/renouveler').subscribe({
        next: n => { this.renouvellementEnCours = false; if (this.session()) this.enregistrer(n); },
        error: () => { this.renouvellementEnCours = false; }
      }));
    }
  }

  private enregistrer(s: Session): void {
    sessionStorage.setItem(CLE, JSON.stringify(s));
    sessionStorage.setItem(CLE_ACTIVITE, String(this.derniereActivite));
    this.session.set(s);
  }

  a(...roles: string[]): boolean {
    const u = this.utilisateur();
    return !!u && (u.roles.includes('ADMIN') || roles.some(r => u.roles.includes(r)));
  }

  chargerHabilitations(): Observable<unknown> {
    return this.api.get<string[]>('/habilitations/miennes').pipe(tap(h => this.habilitations.set(new Set(h))));
  }

  /** L'administrateur garde toutes les fonctionnalités ; les autres profils attendent le chargement de leurs habilitations. */
  peut(code: string): boolean {
    return this.a('ADMIN') || (this.habilitations()?.has(code) ?? false);
  }

  estComptable(): boolean { return this.a('COMPTABLE_PRINCIPAL', 'COMPTABLE_SECONDAIRE', 'COMPTABLE_ORDRE'); }
  estOrdonnateur(): boolean { return this.a('ORDONNATEUR_PRINCIPAL', 'ORDONNATEUR_DELEGUE', 'ORDONNATEUR_SECONDAIRE'); }

  /** Session de l'onglet, si son jeton est encore valable et si l'inactivité n'a pas dépassé le délai (rechargement après une veille). */
  private restaurer(): Session | null {
    try {
      const s = JSON.parse(sessionStorage.getItem(CLE) ?? 'null') as Session | null;
      const activite = Number(sessionStorage.getItem(CLE_ACTIVITE)) || 0;
      const inactif = Date.now() - activite > (s?.inactiviteMinutes ?? 15) * 60_000;
      return s && new Date(s.expiration) > new Date() && !inactif ? s : null;
    } catch { return null; }
  }
}

export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  if (!auth.connecte()) return inject(Router).createUrlTree(['/connexion']);
  // Mot de passe initial ou réinitialisé : seule la page « Mon mot de passe » est accessible.
  if (auth.utilisateur()?.motDePasseAChanger) return state.url.startsWith('/mon-compte') || inject(Router).createUrlTree(['/mon-compte']);
  return auth.habilitations() ? true : auth.chargerHabilitations().pipe(map(() => true), catchError(() => of(true)));
};

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const notif = inject(NotificationService);
  const t = auth.token;
  const r = t ? req.clone({ setHeaders: { Authorization: `Bearer ${t}` } }) : req;
  return next(r).pipe(catchError((e: HttpErrorResponse) => {
    if (req.url.endsWith('/auth/deconnexion')) return throwError(() => e);
    if (e.status === 401 && !req.url.endsWith('/auth/login')) auth.deconnecter('session');
    else if (e.status === 403 && auth.utilisateur()?.motDePasseAChanger) return throwError(() => e);
    else notif.erreur(e);
    return throwError(() => e);
  }));
};
