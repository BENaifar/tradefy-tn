"""Prédictions du module Actuariat : fréquence, coût, prime pure, prime commerciale, marge.

Modèles chargés depuis le dossier models/ (créés par les notebooks) :
  - freq_xgb_poisson.joblib : XGBoost Poisson (fréquence annuelle) + préparation des variables
  - tarification.joblib     : paramètres (coût par sinistre, chargement...) + grille de référence
"""
import json
import os
from functools import lru_cache
from pathlib import Path

import joblib
import numpy as np
import pandas as pd
import xgboost as xgb

RACINE = Path(__file__).resolve().parent.parent
DOSSIER_MODELES = Path(os.environ.get("MODELS_DIR", RACINE / "models"))
DOSSIER_RAPPORTS = Path(os.environ.get("REPORTS_DIR", RACINE / "reports"))
MODEL_VERSION = "freq_xgb_poisson_v1"
COLONNES_CATEGORIELLES = ["Area", "VehBrand", "VehGas", "Region"]   # ordre de l'encodeur du notebook

FICHIERS_METRIQUES = {
    "frequence": "metrics_frequence_final.csv",
    "cout": "metrics_cout.csv",
    "prime": "metrics_prime.csv",
    "provisionnement": "provisionnement_comparaison.csv",
}


class ModelesIndisponibles(RuntimeError):
    pass


@lru_cache(maxsize=1)
def charger_modeles():
    f_freq = DOSSIER_MODELES / "freq_xgb_poisson.joblib"
    f_tarif = DOSSIER_MODELES / "tarification.joblib"
    for f in (f_freq, f_tarif):
        if not f.exists():
            raise ModelesIndisponibles(f"Fichier modèle introuvable : {f}")
    freq = joblib.load(f_freq)
    tarif = joblib.load(f_tarif)
    encodeur = freq["prep"].named_transformers_["cat"]
    categories = {nom: [str(v) for v in valeurs]
                  for nom, valeurs in zip(COLONNES_CATEGORIELLES, encodeur.categories_)}
    return {"prep": freq["prep"], "model": freq["model"], "columns": freq["columns"],
            "config": tarif["config"], "grid": tarif["grid"], "categories": categories}


def metadata():
    m = charger_modeles()
    return {**m["categories"], "chargement_defaut": m["config"]["chargement"],
            "devise": m["config"]["devise"]}


def _features(profil, m):
    for nom in COLONNES_CATEGORIELLES:
        if str(profil[nom]) not in m["categories"][nom]:
            raise ValueError(f"{nom} : valeur inconnue '{profil[nom]}'. "
                             f"Valeurs acceptées : {m['categories'][nom]}")
    ligne = {
        "VehPower": profil["VehPower"],
        "VehAge": min(profil["VehAge"], 20),              # mêmes plafonds qu'à l'entraînement
        "DrivAge": min(profil["DrivAge"], 90),
        "BonusMalus": min(profil["BonusMalus"], 150),
        "LogDensity": float(np.log(profil["Density"])),
        "Area": profil["Area"], "VehBrand": profil["VehBrand"],
        "VehGas": profil["VehGas"], "Region": profil["Region"],
    }
    return pd.DataFrame([ligne])[m["columns"]]


def frequence_annuelle(profil):
    """Sinistres attendus par an (exposition = 1 an, donc décalage nul)."""
    m = charger_modeles()
    X = m["prep"].transform(_features(profil, m))
    return float(m["model"].predict(X, base_margin=np.zeros(1))[0])


def _tarif_reference(profil, chargement, m):
    """Tarif de la grille simple âge x bonus-malus, avec le chargement demandé."""
    cfg = m["config"]
    age = pd.cut(pd.Series([min(profil["DrivAge"], 90)]), [17, 25, 35, 45, 55, 65, 100]).astype(str).iloc[0]
    bm = pd.cut(pd.Series([min(profil["BonusMalus"], 150)]).clip(upper=200),
                [0, 60, 80, 100, 200]).astype(str).iloc[0]
    defaut = cfg["pp_global"] * (1 + cfg["chargement"])
    tarif = float(m["grid"]["tarif"].get((age, bm), defaut))
    return tarif / (1 + cfg["chargement"]) * (1 + chargement)    # prime pure de la grille x (1 + chargement)


def simuler(profil, chargement=None):
    m = charger_modeles()
    cfg = m["config"]
    chargement = cfg["chargement"] if chargement is None else chargement
    lam = frequence_annuelle(profil)
    cout = float(cfg["cout_par_sinistre"])
    prime_pure = lam * cout
    tarif = _tarif_reference(profil, chargement, m)
    return {
        "frequence_annuelle": round(lam, 4),
        "probabilite_sinistre_1an": round(float(1 - np.exp(-lam)), 4),
        "cout_par_sinistre": round(cout, 2),
        "prime_pure": round(prime_pure, 2),
        "prime_commerciale": round(prime_pure * (1 + chargement), 2),
        "tarif_reference": round(tarif, 2),
        "marge": round(tarif - prime_pure, 2),
        "chargement": chargement,
        "devise": cfg["devise"],
        "model_version": MODEL_VERSION,
    }


def expliquer(profil):
    """Valeurs SHAP (TreeSHAP exact de XGBoost) de la prime pure d'un profil, en euros.

    Le modèle de fréquence est un Poisson à lien log : les contributions brutes sont additives en
    échelle log (log λ = biais + somme des contributions). On les convertit en euros avec la moyenne
    logarithmique L = (P - P0) / ln(P / P0), ce qui garantit exactement :
        prime de référence P0 + somme des contributions en euros = prime pure P du profil.
    Les colonnes one-hot d'une même variable (ex. Region_R24, Region_R11...) sont regroupées.
    """
    m = charger_modeles()
    cout = float(m["config"]["cout_par_sinistre"])
    # On garde la matrice telle que la renvoie `prep` (creuse) : pour XGBoost, un zéro absent d'une
    # matrice creuse est une valeur manquante, comme à l'entraînement. La densifier changerait la prédiction.
    X = m["prep"].transform(_features(profil, m))

    # Contributions de chaque colonne (TreeSHAP exact). Le biais renvoyé par XGBoost inclut son
    # base_score, que frequence_annuelle() n'utilise pas (base_margin nul) : on recale donc le biais
    # sur la vraie fréquence prédite, pour que base + contributions = log(λ) exactement.
    dm = xgb.DMatrix(X)
    phi = m["model"].get_booster().predict(dm, pred_contribs=True, validate_features=False)[0][:-1]
    lam = float(m["model"].predict(X, base_margin=np.zeros(1))[0])
    biais = float(np.log(lam)) - float(phi.sum())

    noms = [str(n) for n in m["prep"].get_feature_names_out()]
    par_variable = {}
    for nom, valeur in zip(noms, phi):
        _, _, reste = nom.partition("__")                      # "cat__Region_R24" -> "Region_R24"
        variable = next((c for c in m["columns"] if reste == c or reste.startswith(c + "_")), reste)
        par_variable[variable] = par_variable.get(variable, 0.0) + float(valeur)

    somme_log = sum(par_variable.values())
    p0 = cout * float(np.exp(biais))
    prime = cout * float(np.exp(biais + somme_log))
    echelle = (prime - p0) / somme_log if abs(somme_log) > 1e-12 else p0   # moyenne logarithmique

    contributions = [
        {"feature": variable, "shap_eur": round(v * echelle, 2), "shap_log": round(v, 4)}
        for variable, v in sorted(par_variable.items(), key=lambda kv: -abs(kv[1]))
    ]
    return {
        "base_value": round(p0, 2),
        "prediction": round(prime, 2),
        "cout_par_sinistre": round(cout, 2),
        "devise": m["config"]["devise"],
        "model_version": MODEL_VERSION,
        "contributions": contributions,
    }


def charger_metriques():
    sortie = {}
    for cle, nom in FICHIERS_METRIQUES.items():
        fichier = DOSSIER_RAPPORTS / nom
        sortie[cle] = (json.loads(pd.read_csv(fichier).to_json(orient="records", force_ascii=False))
                       if fichier.exists() else [])
    return sortie
