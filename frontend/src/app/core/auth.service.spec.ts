import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Router, provideRouter } from '@angular/router';
import { AuthService, authGuard, authInterceptor } from './auth.service';
import { sessionDeTest } from '../../testing/session';

describe('AuthService', () => {
  function initialiser() {
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()]
    });
    return { auth: TestBed.inject(AuthService), http: TestBed.inject(HttpClient), ctrl: TestBed.inject(HttpTestingController) };
  }

  afterEach(() => sessionStorage.clear());

  it('restaure une session valide et vérifie les rôles', () => {
    sessionDeTest(['COMPTABLE_SECONDAIRE'], 5);
    const { auth } = initialiser();
    expect(auth.connecte()).toBeTrue();
    expect(auth.utilisateur()?.structureId).toBe(5);
    expect(auth.estComptable()).toBeTrue();
    expect(auth.estOrdonnateur()).toBeFalse();
    expect(auth.a('ADMIN')).toBeFalse();
  });

  it('donne tous les droits à l\'administrateur', () => {
    sessionDeTest(['ADMIN']);
    const { auth } = initialiser();
    expect(auth.a('ORDONNATEUR_PRINCIPAL')).toBeTrue();
  });

  it('ignore une session expirée', () => {
    sessionStorage.setItem('gcm.session', JSON.stringify({ token: 't', expiration: '2000-01-01T00:00:00Z', utilisateur: { roles: [] } }));
    const { auth } = initialiser();
    expect(auth.connecte()).toBeFalse();
  });

  it('enregistre la session à la connexion', () => {
    const { auth, ctrl } = initialiser();
    auth.connecter('comptable', 'secret').subscribe();
    const req = ctrl.expectOne('/api/auth/login');
    expect(req.request.body).toEqual({ login: 'comptable', motDePasse: 'secret' });
    req.flush({ token: 'abc', expiration: new Date(Date.now() + 60_000).toISOString(), utilisateur: { roles: ['COMPTABLE_PRINCIPAL'], structureId: 1 } });
    expect(auth.token).toBe('abc');
    expect(sessionStorage.getItem('gcm.session')).toContain('abc');
  });

  it('ajoute le jeton aux requêtes et déconnecte sur 401', () => {
    sessionDeTest(['CONSULTATION']);
    const { auth, http, ctrl } = initialiser();
    const nav = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    http.get('/api/biens').subscribe({ error: () => undefined });
    const req = ctrl.expectOne('/api/biens');
    expect(req.request.headers.get('Authorization')).toBe('Bearer jeton-test');
    req.flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(auth.connecte()).toBeFalse();
    expect(nav).toHaveBeenCalledWith(['/connexion'], { queryParams: { raison: 'session' } });
    ctrl.expectOne('/api/auth/deconnexion').flush({}, { status: 401, statusText: 'Unauthorized' });
  });

  it('ferme la session côté serveur à la déconnexion', () => {
    sessionDeTest(['CONSULTATION']);
    const { auth, ctrl } = initialiser();
    spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    auth.deconnecter();
    const req = ctrl.expectOne('/api/auth/deconnexion');
    expect(req.request.headers.get('Authorization')).toBe('Bearer jeton-test');
    expect(sessionStorage.getItem('gcm.session')).toBeNull();
  });

  it('ne restaure pas une session restée inactive plus de 15 minutes (veille, rechargement)', () => {
    sessionDeTest(['CONSULTATION']);
    sessionStorage.setItem('gcm.activite', String(Date.now() - 16 * 60_000));
    const { auth } = initialiser();
    expect(auth.connecte()).toBeFalse();
  });

  it('avertit pendant la dernière minute puis déconnecte pour inactivité', () => {
    sessionDeTest(['CONSULTATION']);
    const { auth, ctrl } = initialiser();
    const nav = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    const a = auth as unknown as { derniereActivite: number; verifier(): void; activite(): void };
    a.derniereActivite = Date.now() - 14.5 * 60_000;
    a.verifier();
    expect(auth.avertissement()).toBeGreaterThan(0);
    expect(auth.avertissement()).toBeLessThanOrEqual(30);
    a.derniereActivite = Date.now() - 15 * 60_000;
    a.activite();
    expect(auth.connecte()).toBeFalse();
    expect(nav).toHaveBeenCalledWith(['/connexion'], { queryParams: { raison: 'inactivite' } });
    ctrl.expectOne('/api/auth/deconnexion');
  });

  it('renouvelle le jeton proche de son expiration quand l\'agent est actif', () => {
    sessionDeTest(['CONSULTATION']);
    sessionStorage.setItem('gcm.session', JSON.stringify({ ...JSON.parse(sessionStorage.getItem('gcm.session')!), expiration: new Date(Date.now() + 5 * 60_000).toISOString() }));
    const { auth, ctrl } = initialiser();
    (auth as unknown as { verifier(): void }).verifier();
    ctrl.expectOne('/api/auth/renouveler').flush({ token: 'neuf', expiration: new Date(Date.now() + 30 * 60_000).toISOString(), utilisateur: { roles: ['CONSULTATION'] } });
    expect(auth.token).toBe('neuf');
  });

  it('impose le changement du mot de passe initial', () => {
    sessionDeTest(['CONSULTATION']);
    const brut = JSON.parse(sessionStorage.getItem('gcm.session')!);
    brut.utilisateur.motDePasseAChanger = true;
    sessionStorage.setItem('gcm.session', JSON.stringify(brut));
    initialiser();
    const router = TestBed.inject(Router);
    const vers = (url: string) => TestBed.runInInjectionContext(() => authGuard({} as never, { url } as never));
    expect(router.serializeUrl(vers('/existant') as never)).toBe('/mon-compte');
    expect(vers('/mon-compte')).toBeTrue();
  });
});
