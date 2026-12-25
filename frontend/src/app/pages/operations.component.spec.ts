import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { OperationsComponent } from './operations.component';
import { AuthService } from '../core/auth.service';
import { sessionDeTest } from '../../testing/session';

describe('OperationsComponent — habilitations', () => {
  afterEach(() => sessionStorage.clear());

  it('ne propose que les saisies actives pour le profil', () => {
    sessionDeTest(['COMPTABLE_PRINCIPAL']);
    TestBed.configureTestingModule({
      imports: [OperationsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    TestBed.inject(AuthService).habilitations.set(new Set(['VOIR_SORTIES', 'OP_SORTIE_DEFINITIVE', 'OP_RETOUR']));
    const f = TestBed.createComponent(OperationsComponent);
    f.componentRef.setInput('module', 'sorties');
    f.detectChanges();
    const t = (f.nativeElement as HTMLElement).textContent ?? '';
    expect(t).toContain('Sortie définitive');
    expect(t).toContain('Retour de sortie provisoire');
    expect(t).not.toContain('Modèle n°4');
  });

  it('masque le module dont la consultation est désactivée', () => {
    sessionDeTest(['COMPTABLE_PRINCIPAL']);
    TestBed.configureTestingModule({
      imports: [OperationsComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    TestBed.inject(AuthService).habilitations.set(new Set(['OP_SORTIE_DEFINITIVE']));
    const f = TestBed.createComponent(OperationsComponent);
    f.componentRef.setInput('module', 'sorties');
    f.detectChanges();
    const t = (f.nativeElement as HTMLElement).textContent ?? '';
    expect(t).toContain('Ce module est désactivé pour votre profil');
    expect(t).not.toContain('Opérations enregistrées');
  });
});
