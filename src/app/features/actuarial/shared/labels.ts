/**
 * Libellés lisibles des codes du jeu de données freMTPL2.
 * - Zone (Area) : classement de la densité de population de la commune, de A (rural) à F (centre urbain).
 *   Seuils observés dans les données : 50, 100, 500, 2 000 et 10 000 hab./km².
 * - Région : codes INSEE des 22 régions françaises de la classification 1970-2015.
 * - Marque : les groupes B1 à B14 sont anonymisés dans les données publiques ; leur composition n'est pas connue.
 */
export const REGION_LABELS: Record<string, string> = {
  R11: 'Île-de-France',
  R21: 'Champagne-Ardenne',
  R22: 'Picardie',
  R23: 'Haute-Normandie',
  R24: 'Centre',
  R25: 'Basse-Normandie',
  R26: 'Bourgogne',
  R31: 'Nord-Pas-de-Calais',
  R41: 'Lorraine',
  R42: 'Alsace',
  R43: 'Franche-Comté',
  R52: 'Pays de la Loire',
  R53: 'Bretagne',
  R54: 'Poitou-Charentes',
  R72: 'Aquitaine',
  R73: 'Midi-Pyrénées',
  R74: 'Limousin',
  R82: 'Rhône-Alpes',
  R83: 'Auvergne',
  R91: 'Languedoc-Roussillon',
  R93: "Provence-Alpes-Côte d'Azur",
  R94: 'Corse',
};

export function regionLabel(code: string): string {
  const nom = REGION_LABELS[code];
  return nom ? `${code} · ${nom}` : code;
}

/** Zone déduite de la densité (hab./km²), d'après les seuils observés dans les données freMTPL2. */
export function zoneFromDensity(densite: number): string {
  if (densite <= 50) {
    return 'A';
  }
  if (densite <= 100) {
    return 'B';
  }
  if (densite <= 500) {
    return 'C';
  }
  if (densite <= 2000) {
    return 'D';
  }
  if (densite <= 10000) {
    return 'E';
  }
  return 'F';
}

const ZONE_PLAGES: Record<string, string> = {
  A: 'moins de 50',
  B: '50 – 100',
  C: '100 – 500',
  D: '500 – 2 000',
  E: '2 000 – 10 000',
  F: 'plus de 10 000',
};

/** Libellé court d'une zone avec sa plage de densité en hab./km². */
export function zoneLabel(code: string): string {
  const plage = ZONE_PLAGES[code];
  return plage ? `${code} · ${plage}` : code;
}

export function brandLabel(code: string): string {
  return `Groupe ${code}`;
}
