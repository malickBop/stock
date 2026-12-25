import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ReferentielsComponent } from './referentiels.component';
import { sessionDeTest } from '../../testing/session';

describe('ReferentielsComponent — utilisateurs', () => {
  afterEach(() => sessionStorage.clear());

  function texte(roles: string[]) {
    sessionDeTest(roles);
    TestBed.configureTestingModule({
      imports: [ReferentielsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const f = TestBed.createComponent(ReferentielsComponent);
    f.componentRef.setInput('onglet', 'utilisateurs');
    f.detectChanges();
    return (f.nativeElement as HTMLElement).textContent ?? '';
  }

  it('réserve la gestion des comptes à l\'administrateur, même par adresse directe', () => {
    const t = texte(['COMPTABLE_PRINCIPAL']);
    expect(t).toContain('Réservé à l\'administrateur fonctionnel');
    expect(t).not.toContain('Nouvel utilisateur');
  });

  it('affiche la gestion des comptes à l\'administrateur', () => {
    expect(texte(['ADMIN'])).toContain('Nouvel utilisateur');
  });
});

describe('ReferentielsComponent — commissions', () => {
  afterEach(() => sessionStorage.clear());

  function texte(roles: string[]) {
    sessionDeTest(roles);
    TestBed.configureTestingModule({
      imports: [ReferentielsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const f = TestBed.createComponent(ReferentielsComponent);
    f.componentRef.setInput('onglet', 'commissions');
    f.detectChanges();
    return (f.nativeElement as HTMLElement).textContent ?? '';
  }

  it('permet à l\'administrateur et à l\'ordonnateur délégué de constituer la commission', () => {
    expect(texte(['ADMIN'])).toContain('Constituer la commission annuelle');
    TestBed.resetTestingModule();
    expect(texte(['ORDONNATEUR_DELEGUE'])).toContain('Constituer la commission annuelle');
  });

  it('ne la propose pas au comptable', () => {
    expect(texte(['COMPTABLE_PRINCIPAL'])).not.toContain('Constituer la commission annuelle');
  });
});

describe('ReferentielsComponent — habilitations', () => {
  afterEach(() => sessionStorage.clear());

  it('affiche la matrice à l\'administrateur et enregistre les fonctionnalités décochées', () => {
    sessionDeTest(['ADMIN']);
    TestBed.configureTestingModule({
      imports: [ReferentielsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const http = TestBed.inject(HttpTestingController);
    const f = TestBed.createComponent(ReferentielsComponent);
    f.componentRef.setInput('onglet', 'habilitations');
    f.detectChanges();
    http.expectOne('/api/habilitations').flush({
      fonctionnalites: [{ code: 'OP_REFORME', groupe: 'Autres opérations', libelle: 'Réforme' }, { code: 'MODELE_05', groupe: 'Modèles réglementaires', libelle: 'Modèle n°5' }],
      roles: ['COMPTABLE_PRINCIPAL', 'MAGASINIER'], retraits: [{ role: 'MAGASINIER', fonctionnalite: 'OP_REFORME' }]
    });
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.textContent).toContain('Modèles réglementaires');
    const cases = el.querySelectorAll<HTMLInputElement>('table.habilitations input[type=checkbox]');
    expect(cases.length).toBe(4);
    expect(cases[1].checked).toBeFalse();
    cases[2].click();
    f.componentInstance.enregistrerHabilitations();
    const req = http.expectOne(r => r.method === 'PUT' && r.url === '/api/habilitations');
    expect(req.request.body).toEqual([{ role: 'MAGASINIER', fonctionnalite: 'OP_REFORME' }, { role: 'COMPTABLE_PRINCIPAL', fonctionnalite: 'MODELE_05' }]);
  });

  it('la réserve à l\'administrateur', () => {
    sessionDeTest(['COMPTABLE_PRINCIPAL']);
    TestBed.configureTestingModule({
      imports: [ReferentielsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const f = TestBed.createComponent(ReferentielsComponent);
    f.componentRef.setInput('onglet', 'habilitations');
    f.detectChanges();
    expect((f.nativeElement as HTMLElement).textContent).toContain('Réservé à l\'administrateur fonctionnel');
    expect((f.nativeElement as HTMLElement).textContent).not.toContain('Habilitations par profil');
  });
});
