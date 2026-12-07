# Intégration des modules Marchés, Trading et Portefeuille (frontend)

Branche : `feature/integration-trading-front` (créée depuis `Trading-academy-Front`, commit `47c95e3`).
Source intégrée : le frontend du projet « tradefy-tn-trading-simulation » (en lecture seule, non modifié).
Backend associé : branche `feature/integration-trading-back`.

## Principe

Le commit initial commun `e1ab2a7` ne contient que le backend : il n'existe donc pas de base commune pour une fusion à trois points du frontend. **Tous les fichiers existants de Tradefy sont conservés** (authentification, guards, intercepteur JWT, Learning, cours, quiz, Coach IA, simulateur, Trading Arena, CO-OP, landing, styles globaux).

Les modules des collègues ont été ajoutés tels quels, puis raccordés aux points d'accroche que les collègues avaient eux-mêmes balisés par `MARKET-PORTFOLIO: start/end`.

## Fichiers ajoutés (190)

- `src/app/features/market-data/` : marchés, fiche instrument, graphiques en chandeliers et indicateurs (SMA, EMA, WMA, RSI, MACD, Bollinger), watchlist, client STOMP, administration des données de marché
- `src/app/features/portfolio/` : vue d'ensemble, bureau d'ordres (`/portfolio/orders`), carnet d'ordres, ticket d'ordre, simulateur d'achat, positions, activité, allocation, performance, classement, **prévision de volatilité** (modèle ML), administration des portefeuilles
- `src/app/shared/ui/` : composants `tx-*` (panneaux, jauges, graphiques, toasts, tiroir, confirmation…), pipes, validateurs et styles

Aucun sélecteur Angular ni nom de classe ne fait doublon avec le code existant.

## Fichiers existants modifiés (raccordement uniquement)

| Fichier | Changement |
|---|---|
| `app.module.ts` | Import de `SharedUiModule`, `MarketDataModule` et `PortfolioModule` |
| `app-routing.module.ts` | Routes `/markets`, `/markets/:ticker`, `/chart`, `/chart/:ticker`, `/watchlist`, `/portfolio`, `/portfolio/orders`, `/portfolio/positions`, `/portfolio/activity`, `/portfolio/allocation`, `/portfolio/performance`, `/leaderboard` (toutes protégées par `AuthGuard`), plus l'alias `/trading` vers `/portfolio/orders`. Les routes existantes ne changent pas. |
| `navbar.component.html` | Liens « Live Markets », « Trading Desk » et « Portfolio », visibles une fois connecté |
| `profile.component.html` (dashboard) | Section « Markets & Portfolio » dans la barre latérale, bandeau portefeuille, watchlist **en temps réel** à la place du panneau « illustrative data », 3 actions rapides, rangée des modules |
| `admin-dashboard.component.html/.ts` | Vues « Données de marché » et « Portefeuilles » dans la section « Marchés & Portefeuilles » |
| `features/market-data/services/stomp.service.ts` | **JWT envoyé à la connexion STOMP** (`beforeConnect`) : le backend exige le token sur `/ws`, comme sur `/ws-coop`. Le token rafraîchi par l'intercepteur est repris à chaque reconnexion. |
| `angular.json` | Plafond de taille du bundle initial : alerte à 3 Mo, erreur à 3,5 Mo (voir « Taille du bundle ») |

## Identité visuelle

Aucune nouvelle palette n'est introduite :

- `shared/ui/styles/_tokens.scss` : les jetons dérivent des variables globales de Tradefy (`--bg`, `--surface`, `--surface-2`, `--border`, `--accent-silver`, `--accent-silver-bright`, `--accent-green`, `--accent-red`).
- L'ambre `#f59e0b`, le bleu `#60a5fa` et le violet `#a78bfa`, déjà utilisés par les modules Learning et CO-OP, remplacent les teintes propres aux collègues (`#e5c07b`, `#8fb3ff`, `#d0a2f7`).
- Le bureau d'ordres et le simulateur d'achat avaient un thème vert sauge. Ils ont été ramenés aux neutres noir et argent de Tradefy ; le vert et le rouge restent réservés aux gains et pertes.
- Les rouges clairs (`#fca5a5`, `#ffa69e`) sont alignés sur `--accent-red`.

## Validation (2026-12-07)

| Contrôle | Résultat |
|---|---|
| `ng build` (production) | OK : 2,97 Mo bruts, **482 Ko transférés** (avant intégration : 2,03 Mo / 400 Ko) |
| `ng test` (ChromeHeadless) | **59 / 59** réussis : les 20 tests existants et les 39 des modules intégrés. Avant intégration : 20 / 20 |
| Doublons de sélecteurs et de classes | 0 |

## Taille du bundle

Les modules des collègues sont chargés au démarrage, car le dashboard et l'admin intègrent leurs composants. L'intégration ajoute environ 0,94 Mo bruts, soit environ 82 Ko compressés. Piste d'amélioration : découper les pages Marchés et Portefeuille en modules chargés à la demande (*lazy loading*), en ne gardant au démarrage que les widgets du dashboard. Cela permettrait de revenir au plafond d'origine (2,5 Mo).

## Points restants

- Le parcours complet dans un navigateur réel (connexion, puis chaque page) n'a pas pu aller jusqu'au bout : le serveur MariaDB de test s'est arrêté pendant l'essai. Les API et WebSockets utilisés par ces pages sont validés côté backend (38/38 REST, 15/15 WebSocket).
