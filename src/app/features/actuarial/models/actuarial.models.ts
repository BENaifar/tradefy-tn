// ---------- Simulation de prime ----------
export interface Profile {
  vehPower: number;
  vehAge: number;
  drivAge: number;
  bonusMalus: number;
  density: number;
  area: string;
  vehBrand: string;
  vehGas: string;
  region: string;
}

export type Strategie = 'CONSERVATRICE' | 'NEUTRE' | 'AGRESSIVE';

export interface PremiumSimulationRequest {
  profile: Profile;
  productId: number | null;
  strategie?: Strategie;
}

export interface PremiumSimulation {
  id: number;
  createdAt: string;
  productId: number;
  productName: string;
  frequenceAnnuelle: number;
  probabiliteSinistre1An: number;
  coutParSinistre: number;
  primePure: number;
  primeCommerciale: number;
  tarifReference: number;
  marge: number;
  chargement: number;
  devise: string;
  modelVersion: string;
  strategie: Strategie;
}

/** Explication SHAP d'une prime pure (réponse de POST /api/actuarial/explain). */
export interface ShapContribution {
  feature: string; // nom freMTPL2 : DrivAge, BonusMalus, ...
  shap_eur: number; // contribution en € de prime pure (> 0 : augmente la prime)
  shap_log?: number; // contribution brute (échelle log de la fréquence)
}

export interface ShapExplanation {
  base_value: number; // prime pure de référence du modèle (€)
  prediction: number; // prime pure de ce profil (€)
  cout_par_sinistre: number;
  devise: string;
  model_version: string;
  contributions: ShapContribution[];
}

export interface Product {
  id: number;
  nom: string;
  type: 'AUTO' | 'SANTE';
  chargement: number;
  actif: boolean;
}

export interface ProductUpdate {
  chargement?: number;
  actif?: boolean;
}

/** Valeurs acceptées par le modèle (noms identiques à ceux du service Python). */
export interface Metadata {
  Area: string[];
  VehBrand: string[];
  VehGas: string[];
  Region: string[];
  chargement_defaut: number;
  devise: string;
}

// ---------- Portefeuille d'assurance ----------
export interface PortfolioRequest {
  nbContrats: number;
  productId?: number | null;
  strategie?: Strategie;
  ratioFrais?: number | null;
  graine?: number | null;
  tarification?: Tarification;
}

export type Tarification = 'GRILLE' | 'MODELE';

/** Résultat du portefeuille selon la prime facturée (mêmes contrats, mêmes sinistres). */
export interface PortfolioScenario {
  primes_facturees: number;
  loss_ratio_attendu: number;
  loss_ratio_realise: number;
  combined_ratio_attendu: number;
  combined_ratio: number;
  marge_technique: number;
  marge_technique_attendue: number;
  nb_sous_tarifes: number;
}

export interface PortfolioTotals {
  n: number;
  primes_facturees: number;
  prime_pure: number;
  sinistres_simules: number;
  loss_ratio_attendu: number;
  loss_ratio_realise: number;
  combined_ratio: number;
  combined_ratio_attendu: number;
  marge_technique: number;
  frais: number;
  prime_commerciale_modele: number;
  nb_sinistres_simules: number;
  nb_sous_tarifes: number;
  nb_sur_tarifes: number;
  nb_equilibres: number;
}

export interface PortfolioSegment {
  segment: string;
  n: number;
  primes_facturees: number;
  prime_pure: number;
  sinistres_simules: number;
  loss_ratio_attendu: number;
  loss_ratio_realise: number;
  combined_ratio: number;
  marge_technique: number;
  nb_sous_tarifes: number;
}

export interface PortfolioContract {
  id: number;
  DrivAge: number;
  BonusMalus: number;
  VehPower: number;
  VehAge: number;
  Density: number;
  Area: string;
  VehBrand: string;
  Region: string;
  prime_pure: number;
  tarif: number;
  ecart: number;
}

export interface PortfolioResult {
  n_contrats: number;
  graine: number;
  chargement: number;
  ratio_frais: number;
  devise: string;
  model_version: string;
  cout_par_sinistre: number;
  tarification: Tarification;
  comparaison: { grille: PortfolioScenario; modele: PortfolioScenario };
  hypotheses: { seuil_sur_tarif: number; forme_gamma: number };
  totaux: PortfolioTotals;
  segments: { age: PortfolioSegment[]; zone: PortfolioSegment[]; bonus_malus: PortfolioSegment[] };
  contrats_sous_tarifes: PortfolioContract[];
  contrats_sur_tarifes: PortfolioContract[];
}

export interface PortfolioSimulation {
  id: number;
  createdAt: string;
  nom: string;
  resultat: PortfolioResult;
}

// ---------- Pont salle de marché : réserves investies ----------
export interface ReserveInvestmentRequest {
  montantEur?: number | null;
  partReservePct?: number | null;
  tauxChange?: number | null;
  lignes: { ticker: string; poids: number }[];
}

export interface ReserveInvestmentLine {
  ticker: string;
  nom: string;
  poidsCible: number;
  poidsActuel: number;
  quantite: number;
  prixEntree: number;
  prixActuel: number;
  valeurTnd: number;
  plusValueTnd: number;
  variation: number;
}

export interface ReserveInvestment {
  id: number;
  createdAt: string;
  reserveSimulationId: number | null;
  devise: string;
  deviseMarche: string;
  tauxChange: number;
  montantInvesti: number;
  montantInvestiTnd: number;
  fraisTnd: number;
  cashResiduelTnd: number;
  lignes: ReserveInvestmentLine[];
  valeurMarcheTnd: number;
  valeurTotaleTnd: number;
  resultatFinancierTnd: number;
  resultatFinancierEur: number;
  rendement: number;
  concentrationMax: number;
  seuilConcentration: number;
  coursIndisponibles: string[];
  marcheOuvert: boolean;
}

// ---------- Admin : usage du module ----------
export interface AdminUsageBlock {
  total: number;
  utilisateurs: number;
  derniere: string | null;
}

export interface AdminStats {
  genereLe: string;
  utilisateursActifs: number;
  simulationsPrime: AdminUsageBlock & {
    parStrategie: Record<string, number>;
    versionsModele: Record<string, number>;
  };
  provisionnements: AdminUsageBlock & { parMethode: Record<string, number> };
  portefeuilles: AdminUsageBlock & { contratsSimules: number };
  reservesInvesties: AdminUsageBlock & { montantInvestiEur: number };
}

// ---------- Situation de l'assureur (synthèse) ----------
export interface Situation {
  genereLe: string;
  statut: 'CRITIQUE' | 'ATTENTION' | 'OK' | 'VIDE';
  technique: {
    portefeuilleId: number;
    strategie: Strategie;
    tarification: Tarification;
    primesFacturees: number;
    lossRatio: number;
    combinedRatio: number;
    margeTechnique: number;
  } | null;
  financier: {
    investissementId: number;
    montantInvestiEur: number;
    resultatEur: number;
    rendement: number;
  } | null;
  global: { resultatEur: number } | null;
  provisionnement: {
    reserveSimulationId: number;
    methode: string;
    reserveTotale: number;
    capitalSupplementaire: number | null;
  } | null;
  couverture: { taux: number; niveau: 'OK' | 'ATTENTION' | 'CRITIQUE' } | null;
  choc: {
    nom: string;
    chocFrequencePct: number;
    chocCoutPct: number;
    chocActionsPct: number;
    combinedRatio: number | null;
    resultatGlobalEur: number | null;
    couverture: number | null;
    niveauCouverture: 'OK' | 'ATTENTION' | 'CRITIQUE' | null;
  } | null;
  boucle: { numero: number; libelle: string; fait: boolean; route: string; detail: string }[];
  alertes: RiskAlert[];
}

// ---------- Stress test ----------
export interface StressScenarioInput {
  nom: string;
  chocFrequencePct: number;
  chocCoutPct: number;
  chocActionsPct: number;
}

export interface StressResult extends StressScenarioInput {
  facteurSinistres: number;
  technique: {
    sinistres: number;
    lossRatio: number;
    combinedRatio: number;
    margeTechnique: number;
    deltaMarge?: number;
    deltaCombinedPoints?: number;
  } | null;
  financier: {
    valeurTnd: number;
    resultatTnd: number;
    resultatEur: number;
    rendement: number;
    deltaEur?: number;
  } | null;
  couverture: { taux: number; niveau: 'OK' | 'ATTENTION' | 'CRITIQUE' } | null;
  global: { resultatEur: number; deltaEur?: number } | null;
}

export interface StressResponse {
  sources: { portefeuilleId: number | null; investissementId: number | null };
  base: StressResult;
  resultats: StressResult[];
}

// ---------- Risk Desk ----------
export type NiveauAlerte = 'CRITIQUE' | 'ATTENTION' | 'INFO' | 'OK';

export interface RiskAlert {
  niveau: NiveauAlerte;
  code: string;
  titre: string;
  detail: string;
}

export interface RiskSegment {
  dimension: string;
  segment: string;
  n: number;
  combinedRatio: number;
  margeTechnique: number;
}

export interface RiskPortfolio {
  id: number;
  createdAt: string;
  nom: string;
  nbContrats: number;
  strategie: Strategie;
  tarification: Tarification;
  chargement: number;
  ratioFrais: number;
  devise: string;
  modelVersion: string;
  primesFacturees: number;
  primePureAttendue: number;
  sinistresSimules: number;
  lossRatio: number;
  lossRatioAttendu: number;
  combinedRatio: number;
  combinedRatioAttendu: number;
  margeTechnique: number;
  nbSousTarifes: number;
  partSousTarifes: number;
  comparaison?: { grille: PortfolioScenario; modele: PortfolioScenario };
  segmentsDeficitaires: RiskSegment[];
}

export interface RiskReserveYear {
  annee: number;
  paye: number;
  coutUltime: number;
  reserve: number;
}

export interface RiskReserve {
  id: number;
  createdAt: string;
  methode: string;
  reserveTotale: number;
  erreurType: number | null;
  coefficientVariation: number | null;
  intervalle: number[] | null;
  quantile995: number | null;
  capitalSupplementaire: number | null;
  parAnnee: RiskReserveYear[];
}

export interface RiskDesk {
  genereLe: string;
  statut: 'CRITIQUE' | 'ATTENTION' | 'OK' | 'VIDE';
  portefeuille: RiskPortfolio | null;
  provisionnement: RiskReserve | null;
  alertes: RiskAlert[];
}

// ---------- Provisionnement ----------
export type ReserveMethod = 'chain_ladder' | 'mack' | 'bornhuetter_ferguson';

export interface TriangleData {
  annees: number[];
  triangle_cumule: (number | null)[][];
}

export interface ReserveRequest {
  methode: ReserveMethod;
  annees: number[];
  triangleCumule: (number | null)[][];
  coutUltimeAPriori?: number | null;
  niveauConfiance?: number | null;
}

export interface ReserveYear {
  annee: number;
  paye: number;
  cout_ultime: number;
  reserve: number;
  erreur_type: number | null;
}

export interface ReserveResult {
  methode: string;
  facteurs_developpement: number[];
  par_annee: ReserveYear[];
  reserve_totale: number;
  erreur_type_totale: number | null;
  intervalle: number[] | null;
  quantile_995: number | null;
}

export interface ReserveSimulation {
  id: number;
  createdAt: string;
  methode: string;
  resultat: ReserveResult;
}

export interface ReserveHistoryItem {
  id: number;
  createdAt: string;
  methode: string;
  reserveTotale: number;
  erreurTypeTotale: number | null;
}

// ---------- Commun ----------
export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export type MetricRow = Record<string, string | number | null>;

export interface ModelMetrics {
  frequence: MetricRow[];
  cout: MetricRow[];
  prime: MetricRow[];
  provisionnement: MetricRow[];
}
