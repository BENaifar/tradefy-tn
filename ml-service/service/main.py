"""Service ML du module Actuariat (FastAPI).

Lancer depuis le dossier du projet :   python -m uvicorn service.main:app
Documentation interactive :            http://127.0.0.1:8000/docs
"""
from typing import Literal, Optional

from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, ConfigDict, Field

from . import portfolio, premium
from .reserve import calculer_reserve, triangle_demo

app = FastAPI(title="Module Actuariat - Service ML", version="1.0.0")


# ---------- Modèles de données (conformes au contrat docs/openapi_service_ml.yaml) ----------

class Profile(BaseModel):
    model_config = ConfigDict(json_schema_extra={"examples": [{
        "VehPower": 9, "VehAge": 2, "DrivAge": 25, "BonusMalus": 100, "Density": 3000,
        "Area": "D", "VehBrand": "B12", "VehGas": "Regular", "Region": "R24"}]})

    VehPower: int = Field(ge=0)
    VehAge: int = Field(ge=0)
    DrivAge: int = Field(ge=18)
    BonusMalus: int = Field(ge=50)
    Density: float = Field(ge=1)
    Area: Literal["A", "B", "C", "D", "E", "F"]
    VehBrand: str
    VehGas: Literal["Regular", "Diesel"]
    Region: str


class PremiumRequest(Profile):
    chargement: Optional[float] = Field(default=None, ge=0, le=2)


class ClaimProbability(BaseModel):
    frequence_annuelle: float
    probabilite_sinistre_1an: float
    model_version: str


class ClaimCost(BaseModel):
    cout_par_sinistre: float
    cout_annuel_attendu: float
    devise: str
    model_version: str


class Premium(BaseModel):
    frequence_annuelle: float
    probabilite_sinistre_1an: float
    cout_par_sinistre: float
    prime_pure: float
    prime_commerciale: float
    tarif_reference: float
    marge: float
    chargement: float
    devise: str
    model_version: str


class ShapContribution(BaseModel):
    feature: str
    shap_eur: float   # contribution en euros de prime pure (> 0 : augmente la prime)
    shap_log: float   # contribution brute, en échelle log de la fréquence


class ShapExplanation(BaseModel):
    base_value: float          # prime pure de référence du modèle (profil moyen), en euros
    prediction: float          # prime pure de ce profil : base_value + somme des shap_eur
    cout_par_sinistre: float
    devise: str
    model_version: str
    contributions: list[ShapContribution]


class PortfolioRequest(BaseModel):
    n_contrats: int = Field(ge=10, le=20000)
    chargement: Optional[float] = Field(default=None, ge=0, le=2)
    ratio_frais: float = Field(default=0.15, ge=0, le=0.9)
    graine: int = 42
    tarification: Literal["grille", "modele"] = "grille"


class ReserveRequest(BaseModel):
    model_config = ConfigDict(json_schema_extra={"examples": [
        {"methode": "mack", **triangle_demo(), "niveau_confiance": 0.95}
    ]})

    methode: Literal["chain_ladder", "mack", "bornhuetter_ferguson"]
    annees: list[int]
    triangle_cumule: list[list[Optional[float]]]
    cout_ultime_a_priori: Optional[float] = Field(default=None, gt=0)
    niveau_confiance: float = Field(default=0.95, gt=0.5, lt=1)


class ParAnnee(BaseModel):
    annee: int
    paye: float
    cout_ultime: float
    reserve: float
    erreur_type: Optional[float] = None


class ReserveResult(BaseModel):
    methode: str
    facteurs_developpement: list[float]
    par_annee: list[ParAnnee]
    reserve_totale: float
    erreur_type_totale: Optional[float] = None
    intervalle: Optional[list[float]] = None
    quantile_995: Optional[float] = None


def _appeler(fonction, *args):
    """Traduit les erreurs métier en réponses HTTP claires."""
    try:
        return fonction(*args)
    except premium.ModelesIndisponibles as e:
        raise HTTPException(status_code=503, detail=str(e))
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e))


# ---------- Endpoints ----------

@app.get("/health")
def health():
    try:
        premium.charger_modeles()
        charges = True
    except premium.ModelesIndisponibles:
        charges = False
    return {"status": "ok", "modules": ["reserve", "premium"],
            "model_version": premium.MODEL_VERSION, "modeles_charges": charges}


@app.get("/models/metadata")
def models_metadata():
    return _appeler(premium.metadata)


@app.get("/models/metrics")
def models_metrics():
    return premium.charger_metriques()


@app.post("/predict/claim-probability", response_model=ClaimProbability)
def predict_claim_probability(profil: Profile):
    res = _appeler(premium.simuler, profil.model_dump())
    return {k: res[k] for k in ("frequence_annuelle", "probabilite_sinistre_1an", "model_version")}


@app.post("/predict/claim-cost", response_model=ClaimCost)
def predict_claim_cost(profil: Profile):
    res = _appeler(premium.simuler, profil.model_dump())
    return {"cout_par_sinistre": res["cout_par_sinistre"], "cout_annuel_attendu": res["prime_pure"],
            "devise": res["devise"], "model_version": res["model_version"]}


@app.post("/predict/premium", response_model=Premium)
def predict_premium(req: PremiumRequest):
    donnees = req.model_dump()
    chargement = donnees.pop("chargement")
    return _appeler(premium.simuler, donnees, chargement)


@app.post("/explain/premium", response_model=ShapExplanation)
def explain_premium(profil: Profile):
    """Valeurs SHAP de la prime pure : pourquoi ce profil paie plus ou moins que la référence."""
    return _appeler(premium.expliquer, profil.model_dump())


@app.post("/predict/portfolio")
def predict_portfolio(req: PortfolioRequest):
    """Simule un portefeuille de contrats : primes, sinistres simulés, loss/combined ratio, segments."""
    return _appeler(portfolio.simuler_portefeuille, req.n_contrats, req.chargement, req.ratio_frais, req.graine, req.tarification)


@app.get("/reserve/demo")
def reserve_demo():
    """Triangle de démonstration (Taylor & Ashe) au format de /predict/reserve."""
    return triangle_demo()


@app.post("/predict/reserve", response_model=ReserveResult)
def predict_reserve(req: ReserveRequest):
    return _appeler(calculer_reserve, req.methode, req.annees, req.triangle_cumule,
                    req.cout_ultime_a_priori, req.niveau_confiance)
