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
