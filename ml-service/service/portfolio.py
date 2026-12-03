"""Simulation d'un portefeuille de contrats auto : primes facturées, sinistres simulés, ratios, segments.

- Contrats : générés au hasard (graine fixe = résultat reproductible) avec des distributions proches de freMTPL2.
- Prime pure : modèle de fréquence XGBoost (premium.py) x coût moyen par sinistre.
- Prime facturée : soit le tarif de référence = grille simple âge x bonus-malus (ce que l'assureur facture sans IA),
  soit le prix du modèle (prime pure x (1 + chargement)), au chargement demandé (stratégie tarifaire).
  Le résultat compare toujours les deux, sur les mêmes contrats et les mêmes sinistres simulés.
- Sinistres simulés : nombre ~ Poisson(fréquence du modèle), coût de chaque sinistre ~ Gamma de moyenne = coût moyen.
"""
import json

import numpy as np
import pandas as pd

from . import premium

# Mêmes bornes que la grille de premium._tarif_reference (intervalles fermés à droite).
BORNES_AGE = [17, 25, 35, 45, 55, 65, 100]
BORNES_BM = [0, 60, 80, 100, 200]

SEUIL_SUR_TARIF = 1.20    # sur-tarifé : tarif facturé > 120 % de la prime commerciale technique du modèle
FORME_GAMMA = 2.0         # coût d'un sinistre ~ Gamma(forme 2) : coefficient de variation ≈ 0,71 (hypothèse pédagogique)

POIDS_MARQUE = {"B12": 0.24, "B1": 0.23, "B2": 0.22}
POIDS_REGION = {"R24": 0.22, "R82": 0.15, "R11": 0.13, "R93": 0.08, "R52": 0.06, "R53": 0.06}

SEGMENTS = {
    "age": ("tranche_age", "Tranche d'âge"),
    "zone": ("Area", "Zone (densité)"),
    "bonus_malus": ("tranche_bm", "Bonus-malus"),
}


def _poids(categories, poids_connus):
    p = np.array([poids_connus.get(c, 0.02) for c in categories], dtype=float)
    return p / p.sum()


def generer_contrats(n, rng, categories):
    age = np.clip(np.round(rng.normal(45, 14, n)), 18, 90).astype(int)
    u = rng.random(n)
    bm = np.where(u < 0.50, 50,
         np.where(u < 0.72, 100,
         np.where(u < 0.94, rng.integers(51, 100, n), rng.integers(101, 151, n)))).astype(int)
    puissance = rng.choice(np.arange(4, 16), n,
                           p=[.07, .18, .12, .14, .13, .12, .10, .05, .03, .02, .02, .02])
    age_veh = np.clip(np.round(rng.gamma(2.0, 3.5, n)), 0, 20).astype(int)
    densite = np.clip(np.round(np.exp(rng.normal(6.6, 1.6, n))), 2, 27000)
    zone = np.select([densite <= 50, densite <= 100, densite <= 500, densite <= 2000, densite <= 10000],
                     ["A", "B", "C", "D", "E"], default="F")
    marques = categories["VehBrand"]
    regions = categories["Region"]
    return pd.DataFrame({
        "VehPower": puissance, "VehAge": age_veh, "DrivAge": age, "BonusMalus": bm, "Density": densite,
        "Area": zone,
        "VehBrand": rng.choice(marques, n, p=_poids(marques, POIDS_MARQUE)),
        "VehGas": rng.choice(categories["VehGas"], n),
        "Region": rng.choice(regions, n, p=_poids(regions, POIDS_REGION)),
    })


def _frequences(df, m):
    """Fréquence annuelle de chaque contrat (mêmes plafonds et même préparation que premium._features)."""
    X = pd.DataFrame({
        "VehPower": df["VehPower"], "VehAge": df["VehAge"].clip(upper=20), "DrivAge": df["DrivAge"].clip(upper=90),
        "BonusMalus": df["BonusMalus"].clip(upper=150), "LogDensity": np.log(df["Density"]),
        "Area": df["Area"], "VehBrand": df["VehBrand"], "VehGas": df["VehGas"], "Region": df["Region"],
    })[m["columns"]]
    matrice = m["prep"].transform(X)            # on garde la matrice creuse (cf. premium.expliquer)
    return m["model"].predict(matrice, base_margin=np.zeros(len(df)))


def _tarifs_grille(df, chargement, m):
    """Tarif de référence de chaque contrat. Calculé une fois par case de la grille (24 cases) avec la
    fonction du simulateur, pour garantir exactement les mêmes montants."""
    ia = np.searchsorted(BORNES_AGE, np.minimum(df["DrivAge"], 90), side="left") - 1
    ib = np.searchsorted(BORNES_BM, np.minimum(df["BonusMalus"], 150), side="left") - 1
    cache = {}
    for a, b in set(zip(ia.tolist(), ib.tolist())):
        # Valeur représentative : la borne haute de la case (intervalle fermé à droite).
        cache[(a, b)] = premium._tarif_reference(
            {"DrivAge": BORNES_AGE[a + 1], "BonusMalus": BORNES_BM[b + 1]}, chargement, m)
    return np.array([cache[(a, b)] for a, b in zip(ia.tolist(), ib.tolist())])


def _ligne(nom, g, ratio_frais):
    primes = float(g["tarif"].sum())
    pure = float(g["prime_pure"].sum())
    sinistres = float(g["sinistres"].sum())
    frais = ratio_frais * primes
    return {
        "segment": str(nom), "n": int(len(g)),
        "primes_facturees": round(primes, 2), "prime_pure": round(pure, 2),
        "sinistres_simules": round(sinistres, 2),
        "loss_ratio_attendu": round(pure / primes, 4), "loss_ratio_realise": round(sinistres / primes, 4),
        "combined_ratio": round(sinistres / primes + ratio_frais, 4),
        "marge_technique": round(primes - sinistres - frais, 2),
        "nb_sous_tarifes": int((g["statut"] == "sous_tarife").sum()),
    }


def _scenario(df, col, ratio_frais):
    """Résultat du portefeuille si l'assureur facture la colonne indiquée (mêmes contrats, mêmes sinistres)."""
    primes = float(df[col].sum())
    pure = float(df["prime_pure"].sum())
    sinistres = float(df["sinistres"].sum())
    frais = ratio_frais * primes
    return {
        "primes_facturees": round(primes, 2),
        "loss_ratio_attendu": round(pure / primes, 4),
        "loss_ratio_realise": round(sinistres / primes, 4),
        "combined_ratio_attendu": round(pure / primes + ratio_frais, 4),
        "combined_ratio": round(sinistres / primes + ratio_frais, 4),
        "marge_technique": round(primes - sinistres - frais, 2),
        "marge_technique_attendue": round(primes - pure - frais, 2),
        "nb_sous_tarifes": int((df[col] < df["prime_pure"]).sum()),
    }


def _contrats(df, colonnes):
    sortie = df[colonnes].copy()
    sortie.insert(0, "id", sortie.index + 1)
    return json.loads(sortie.to_json(orient="records", force_ascii=False))


def simuler_portefeuille(n, chargement=None, ratio_frais=0.15, graine=42, tarification="grille"):
    m = premium.charger_modeles()
    cfg = m["config"]
    chargement = cfg["chargement"] if chargement is None else chargement
    cout = float(cfg["cout_par_sinistre"])
    rng = np.random.default_rng(graine)

    df = generer_contrats(n, rng, m["categories"])
    lam = _frequences(df, m)
    df["prime_pure"] = lam * cout
    df["prime_modele"] = df["prime_pure"] * (1 + chargement)        # prime commerciale technique du modèle
    df["tarif_grille"] = _tarifs_grille(df, chargement, m)           # grille simple âge x bonus-malus
    # Prime facturée : la grille actuelle, ou le prix recommandé par le modèle (prime pure x (1 + chargement)).
    df["tarif"] = df["prime_modele"] if tarification == "modele" else df["tarif_grille"]
    df["ecart"] = df["tarif"] - df["prime_pure"]

    nb = rng.poisson(lam)
    df["sinistres"] = np.where(nb > 0, rng.gamma(shape=FORME_GAMMA * np.maximum(nb, 1), scale=cout / FORME_GAMMA), 0.0)
    df["statut"] = np.select([df["tarif"] < df["prime_pure"], df["tarif"] > SEUIL_SUR_TARIF * df["prime_modele"]],
                             ["sous_tarife", "sur_tarife"], default="equilibre")

    df["tranche_age"] = pd.cut(df["DrivAge"], [17, 25, 35, 45, 55, 65, 200],
                               labels=["18–25 ans", "26–35 ans", "36–45 ans", "46–55 ans", "56–65 ans", "66 ans et +"])
    df["tranche_bm"] = pd.cut(df["BonusMalus"], [49, 79, 99, 100, 120, 1000],
                              labels=["Bonus fort (< 80)", "Bonus (80–99)", "Neutre (100)",
                                      "Malus léger (101–120)", "Malus fort (> 120)"])

    totaux = _ligne("total", df, ratio_frais)
    totaux.update({
        "prime_commerciale_modele": round(float(df["prime_modele"].sum()), 2),
        "frais": round(ratio_frais * totaux["primes_facturees"], 2),
        "combined_ratio_attendu": round(totaux["loss_ratio_attendu"] + ratio_frais, 4),
        "nb_sinistres_simules": int(nb.sum()),
        "nb_sur_tarifes": int((df["statut"] == "sur_tarife").sum()),
        "nb_equilibres": int((df["statut"] == "equilibre").sum()),
    })
    del totaux["segment"]

    segments = {cle: [_ligne(nom, g, ratio_frais) for nom, g in df.groupby(col, observed=True, sort=True)]
                for cle, (col, _) in SEGMENTS.items()}

    cols = ["DrivAge", "BonusMalus", "VehPower", "VehAge", "Density", "Area", "VehBrand", "Region",
            "prime_pure", "tarif", "ecart"]
    sous = df[df["statut"] == "sous_tarife"].assign(ratio=lambda d: d["tarif"] / d["prime_pure"]).nsmallest(15, "ratio")
    sur = df[df["statut"] == "sur_tarife"].assign(ratio=lambda d: d["tarif"] / d["prime_modele"]).nlargest(15, "ratio")
    arrondi = lambda d: d.round({"prime_pure": 2, "tarif": 2, "ecart": 2})

    return {
        "n_contrats": int(n), "graine": int(graine), "chargement": round(float(chargement), 4),
        "ratio_frais": ratio_frais, "devise": cfg["devise"], "model_version": premium.MODEL_VERSION,
        "cout_par_sinistre": round(cout, 2),
        "tarification": tarification.upper(),
        "comparaison": {"grille": _scenario(df, "tarif_grille", ratio_frais),
                        "modele": _scenario(df, "prime_modele", ratio_frais)},
        "hypotheses": {"seuil_sur_tarif": SEUIL_SUR_TARIF, "forme_gamma": FORME_GAMMA},
        "totaux": totaux,
        "segments": segments,
        "contrats_sous_tarifes": _contrats(arrondi(sous), cols),
        "contrats_sur_tarifes": _contrats(arrondi(sur), cols),
    }
