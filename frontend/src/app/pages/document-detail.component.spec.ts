import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { DocumentDetailComponent } from './document-detail.component';
import { sessionDeTest } from '../../testing/session';
import { Signature } from '../core/models';

const pv = {
  id: 35, modele: 1, numero: 'M01-STR-001-2026-00019', titre: 'Procès-verbal de réception', structureId: 1, structureCode: 'STR-001', exercice: 2026,
  statut: 'BROUILLON', requiertCommission: true, numeroVersion: 1, dateCreation: '2026-12-09T11:00:00Z', auteur: 'comptable',
  signatures: [{ id: 1, roleSignature: 'COMPTABLE', signataireNom: 'Comptable', dateSignature: '2026-12-09T11:41:00Z' }] as Signature[], visas: [], pieces: [],
  exigences: [{ libelle: 'Signature Président de la commission', satisfaite: false }, { libelle: 'Visa externe CBM', satisfaite: false }],
  actionsPossibles: ['REJETER'], qualitesSignables: [] as string[]
};
const commission = [{ id: 1, structureId: 1, membres: [
  { id: 1, acteurId: 10, nomComplet: 'Diouf Mamadou Lamine', roleCommission: 'PRESIDENT' },
  { id: 2, acteurId: 11, nomComplet: 'Comptable', roleCommission: 'COMPTABLE_MATIERES' },
  { id: 3, acteurId: 12, nomComplet: 'Personne ressource', roleCommission: 'PERSONNE_RESSOURCE' }] }];

describe('DocumentDetailComponent — signatures', () => {
  afterEach(() => sessionStorage.clear());

  function afficher(roles: string[], document = pv, acteurId?: number) {
    sessionDeTest(roles, 1, acteurId);
    TestBed.configureTestingModule({
      imports: [DocumentDetailComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    });
    const f = TestBed.createComponent(DocumentDetailComponent);
    f.componentRef.setInput('id', '35');
    f.detectChanges();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/documents/35').flush(document);
    http.expectOne(r => r.url === '/api/referentiels/commissions').flush(commission);
    http.expectOne('/api/documents/35/historique').flush([]);
    f.detectChanges();
    return { f, c: f.componentInstance, texte: (f.nativeElement as HTMLElement).textContent ?? '' };
  }

  it('ne propose pas Signer au contrôleur', () => {
    expect(afficher(['CONTROLE']).texte).not.toContain('Signer');
  });

  it('explique au membre non rattaché à la commission pourquoi il ne peut pas signer', () => {
    expect(afficher(['MEMBRE_COMMISSION'], pv, 99).texte).toContain('rattaché à aucun membre de la commission STR-001 2026');
  });

  it('ne laisse un membre signer qu\'en son nom, dans sa qualité', () => {
    const { c } = afficher(['MEMBRE_COMMISSION'], { ...pv, actionsPossibles: ['SIGNER'], qualitesSignables: ['PRESIDENT_COMMISSION'] }, 10);
    c.action('SIGNER');
    expect(c.f.roleSignature).toBe('PRESIDENT_COMMISSION');
    expect(c.membresPour('PRESIDENT_COMMISSION').map(m => m.acteurId)).toEqual([10]);
    expect(c.f.acteurId).toBe(10);
  });

  it('laisse le comptable choisir le membre dont il enregistre la signature papier', () => {
    const { c } = afficher(['COMPTABLE_PRINCIPAL'], { ...pv, actionsPossibles: ['SIGNER'], qualitesSignables: ['PRESIDENT_COMMISSION', 'MEMBRE_COMMISSION'] }, 11);
    expect(c.membresPour('MEMBRE_COMMISSION').map(m => m.acteurId)).toEqual([11, 12]);
  });

  it('repère les membres ayant signé par acteur et par rôle actuel (homonymes, permutations)', () => {
    const { c } = afficher(['COMPTABLE_PRINCIPAL'], { ...pv, actionsPossibles: ['SIGNER'], qualitesSignables: ['PRESIDENT_COMMISSION', 'MEMBRE_COMMISSION'],
      signatures: [{ id: 2, roleSignature: 'PRESIDENT_COMMISSION', acteurId: 12, signataireNom: 'Comptable', dateSignature: '2026-12-09T11:41:00Z' }] }, 11);
    expect(c.membresPour('PRESIDENT_COMMISSION').map(m => m.acteurId)).toEqual([10]);
    expect(c.membresPour('MEMBRE_COMMISSION').map(m => m.acteurId)).toEqual([11, 12]);
  });

  it('ne laisse au contrôleur aucune action : il signe le PV papier, le comptable enregistre son visa', () => {
    const { texte } = afficher(['CONTROLE'], { ...pv, statut: 'EN_ATTENTE_VISA_EXTERNE', actionsPossibles: [] });
    expect(texte).not.toContain('Enregistrer un visa');
    expect(texte).not.toContain('Rejeter');
  });

  it('envoie plusieurs pièces justificatives en un seul import du scan', () => {
    const { c, f } = afficher(['COMPTABLE_PRINCIPAL'], { ...pv, requiertCommission: false, statut: 'EN_ATTENTE_VISA_EXTERNE', exigences: [], actionsPossibles: ['IMPORTER_SCAN', 'REJETER'] }, 11);
    const texte = (f.nativeElement as HTMLElement).textContent ?? '';
    expect(texte).toContain('Importer le scan');
    expect(texte).not.toContain('Enregistrer un visa');
    c.action('IMPORTER_SCAN');
    c.fichiers = [new File(['a'], 'pv.pdf'), new File(['b'], 'facture.pdf')];
    c.confirmer();
    const req = TestBed.inject(HttpTestingController).expectOne('/api/documents/35/scan');
    expect((req.request.body as FormData).getAll('fichier').length).toBe(2);
  });
});
