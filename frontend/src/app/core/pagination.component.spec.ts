import { tranche } from './pagination.component';

describe('tranche (pagination des listes du tableau de bord)', () => {
  const liste = Array.from({ length: 23 }, (_, i) => i + 1);

  it('découpe la page demandée', () => {
    expect(tranche(liste, 1, 10)).toEqual([1, 2, 3, 4, 5, 6, 7, 8, 9, 10]);
    expect(tranche(liste, 3, 10)).toEqual([21, 22, 23]);
  });

  it('ramène une page hors bornes sur la dernière page', () => {
    expect(tranche(liste, 9, 10)).toEqual([21, 22, 23]);
    expect(tranche([], 2, 10)).toEqual([]);
  });
});

describe('ListePaginee', () => {
  it('filtre sans tenir compte des accents ni de la casse, puis pagine', async () => {
    const { ListePaginee } = await import('./pagination.component');
    const { signal } = await import('@angular/core');
    const source = signal(Array.from({ length: 25 }, (_, i) => ({ n: 'OP-' + i, motif: i % 2 ? 'Réforme' : 'Entrée' })));
    const l = new ListePaginee(source, x => [x.n, x.motif], 10);
    expect(l.elements().length).toBe(10);
    l.page.set(3);
    expect(l.elements().length).toBe(5);
    l.chercher('REFORME');
    expect(l.page()).toBe(1);
    expect(l.filtrees().length).toBe(12);
    l.chercher('reforme op-1');
    expect(l.filtrees().map(x => x.n)).toEqual(['OP-1', 'OP-11', 'OP-13', 'OP-15', 'OP-17', 'OP-19']);
  });
});
