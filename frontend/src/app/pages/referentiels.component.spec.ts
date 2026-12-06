import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ReferentielsComponent } from './referentiels.component';
import { sessionDeTest } from '../../testing/session';

describe('ReferentielsComponent — utilisateurs', () => {
  afterEach(() => localStorage.clear());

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
  afterEach(() => localStorage.clear());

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
