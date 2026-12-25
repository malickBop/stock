import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { ReprisesComponent } from './reprises.component';
import { sessionDeTest } from '../../testing/session';
import { ApercuReprise, Reprise } from '../core/models';

describe('ReprisesComponent', () => {
  afterEach(() => sessionStorage.clear());

  const reprise: Reprise = {
    id: 7, structureId: 1, structureCode: 'STR-001', nomFichier: 'immo.xlsx', taille: 10, statut: 'ANALYSE', dateImport: '2026-12-14T10:00:00Z',
    tableaux: [{
      tableau: { feuille: 'Entrées', nature: 'ENTREES', ligneEntete: 2, premiereColonne: 0, derniereColonne: 2, colonnes: { DESIGNATION: 0, QUANTITE: 1, MONTANT: null } },
      titre: 'ENTREES', colonnes: [{ index: 0, lettre: 'A', entete: 'Désignation' }, { index: 1, lettre: 'B', entete: 'Quantité' }, { index: 2, lettre: 'C', entete: 'PU' }],
      nbLignes: 2, apercu: [['Congélateur', '110', '270599']]
    }]
  };
  const apercu: ApercuReprise = {
    lignesEntree: 2, lignesSortie: 1, montantEntrees: 100, montantSorties: 40, montantReste: 60, articlesSansCompte: 1,
    anomalies: [{ feuille: 'Sorties', ligne: 4, message: 'Sortie de 1 « Scanner » sans entrée correspondante disponible : non déduite' }],
    articles: [
      { cle: 'a', designation: 'Congélateur 500L', prixUnitaire: 10, quantiteEntree: 6, quantiteSortie: 0, reste: 6, montantReste: 60, origine: 'BE 07', compteId: null },
      { cle: 'b', designation: 'Ordinateur portable', prixUnitaire: 10, quantiteEntree: 4, quantiteSortie: 4, reste: 0, montantReste: 0, origine: 'BE 06', compteId: 2, sourceCompte: 'PROPOSE' }
    ]
  };

  function monter() {
    sessionDeTest(['COMPTABLE_PRINCIPAL']);
    TestBed.configureTestingModule({ imports: [ReprisesComponent], providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()] });
    const f = TestBed.createComponent(ReprisesComponent);
    const http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    http.match(() => true).forEach(r => r.flush([]));
    return { f, http };
  }

  it('envoie les colonnes choisies et bloque l\'intégration tant qu\'un article restant n\'a pas de compte', () => {
    const { f, http } = monter();
    f.componentInstance.reprise.set(reprise);
    f.detectChanges();
    f.componentInstance.calculer();
    const req = http.expectOne('/api/reprises/7/apercu');
    expect(req.request.body.tableaux[0].colonnes).toEqual({ DESIGNATION: 0, QUANTITE: 1 });
    req.flush(apercu);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.textContent).toContain('1 point(s) à vérifier');
    expect(el.textContent).toContain('Congélateur 500L');
    expect(el.textContent).not.toContain('Ordinateur portable');
    const bouton = Array.from(el.querySelectorAll('button')).find(b => b.textContent?.includes('Intégrer'))!;
    expect(bouton.disabled).toBeTrue();
    f.componentInstance.comptes['a'] = 3;
    f.detectChanges();
    expect(bouton.disabled).toBeFalse();
  });
});
