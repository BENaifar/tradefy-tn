# Intégration du module Trading (backend)

Branche : `feature/integration-trading-back` (créée depuis `Trading-academy-Back`, commit `ec95736`).
Source intégrée : le backend du projet « tradefy-tn-trading-simulation » (en lecture seule, non modifié).

## Méthode

Les deux projets partent du même commit initial `e1ab2a7`. Chaque fichier commun a été classé par une comparaison à trois points (base, notre version, leur version) :

| Cas | Nombre | Décision |
|---|---|---|
| Modifié uniquement chez nous | 21 | Notre version conservée (auth, JWT, refresh tokens, User, réinitialisation du mot de passe…) |
| Modifié uniquement chez eux | 18 | Leur version reprise : nous n'avions pas modifié ces fichiers |
| Modifié des deux côtés | 5 | Fusion manuelle (voir plus bas) |
| Nouveau chez eux | 49 | Ajouté, sans écraser aucun fichier |

## Fichiers ajoutés

- `config/TradingProperties.java`
- `controller/trading/` : `TradingController`, `TradingAdminController`, `VolatilityOutlookController`, `TradingErrorHandler`
- `dto/trading/TradingDtos.java`
- `entity/trading/` : `TradingOrder`, `TradingFill`, `OrderAudit`, `TradingControl`, `CurrencyRate`, `QuoteLiquidity`, ainsi que les enums `OrderStatus`, `OrderType` et `TimeInForce`
- `repository/trading/` : 6 repositories
- `service/trading/` : `TradingService`, `TradingWorker`, `TradingQuotes`, `OrderMailer`, `BuyScenarioCalculator`, `ExtraAssetsMarket`
- `event/OrderNoticeEvent.java`, `exception/TradingException.java`
- `resources/volatility/model.json` (modèle ML embarqué) et `resources/static/trading.html` (page de démonstration)
- Tests : `controller/trading/`, `service/trading/`
- `ml/volatility/` : scripts Python d'entraînement et d'import (optionnels, non requis au démarrage)
- Outils de développement : `dev-mailbox.cjs` (boîte mail locale de test), `start-tradefy.cmd`, `trading-demo.http`
- Documentation : `docs/migrations/2026-12-trading-integration-mysql.sql` et ce fichier

## Fichiers repris des collègues (que nous n'avions pas modifiés)

`MarketDataProperties`, `PortfolioProperties`, `DevTradingController`, `AssetClass` (+ `CURRENCY` et `COMMODITY`), `CashReservation` (+ `remainingQuantity`), `PortfolioTransaction` (`executionId` unique), `BvmtQuoteMapper`, `SimulatedProvider`, `PortfolioRepository`, `IPortfolioTradingGateway`, `PortfolioProvisioner`, `PortfolioServiceImpl`, `PortfolioTradingGatewayImpl`. Pour les tests : `PortfolioControllerIT`, `BvmtQuoteMapperTest`, `SimulatedProviderTest` et `bvmt/market.json`.

`application-local.properties` a aussi été repris, **sans** la ligne `app.jwt.secret=${random.uuid}` : un secret aléatoire à chaque démarrage invaliderait les refresh tokens.

## Fusions manuelles

| Fichier | Résultat |
|---|---|
| `pom.xml` | Aucun changement : `spring-boot-starter-mail` était déjà présent |
| `application.properties` | Aucun changement : MySQL/MariaDB, JWT, Swagger et CORS conservés. Toutes les clés `app.trading.*` ont une valeur par défaut. La configuration PostgreSQL/Neon des collègues n'a **pas** été reprise. |
| `SecurityConfig` | Notre version conservée, avec deux ajouts : poignée de main HTTP `/ws/**` autorisée (le JWT reste exigé au CONNECT STOMP) et en-tête CORS `Idempotency-Key` |
| `GlobalExceptionHandler` | Aucun changement : `NoResourceFoundException` était déjà géré |
| `UserRepository` | Ajout de `lockForPortfolio(id)` (verrou pessimiste) |

## Corrections de problèmes existants avant l'intégration

Les rapports de tests du commit `ec95736` montraient déjà 21 erreurs sur 23 : l'application ne démarrait pas.

1. **Conflit de beans `webSocketConfig`** entre `config/WebSocketConfig` (cotations) et `learning/coop/WebSocketConfig` (CO-OP).
   La configuration CO-OP reste la **seule** à configurer le broker (`/topic`, `/queue`, `/user`) et l'authentification JWT STOMP. `config/WebSocketConfig`, renommée en bean `marketWebSocketConfig`, n'enregistre plus que l'endpoint `/ws`. Le matchmaking, les salles et les duels ne changent pas.
2. **`@ConfigurationPropertiesScan` manquant** dans `Pi5emeApplication` : il avait été remplacé par `@EnableScheduling`. Les deux annotations sont maintenant présentes.

## Nouvelles API

- `/api/trading/**` (utilisateur authentifié) : `status`, `orders` (prévisualisation, création, liste, détail, exécutions, chronologie, annulation, remplacement), `protections`, `book/{ticker}`, `scenarios/buy`, `events`
- `/api/trading/outlook/**` (utilisateur authentifié) : perspective de volatilité (modèle ML)
- `/api/trading/admin/**` (`ROLE_ADMIN`) : pause et reprise de l'exécution, liste de tous les ordres

## Schéma de base de données

Le script `docs/migrations/2026-12-trading-integration-mysql.sql` est **généré à partir du DDL exact d'Hibernate 6.5** (MariaDBDialect), puis comparé à la structure réelle de `pi5eme_db`, lue en lecture seule avec `mysqldump --no-data`.

- **17 tables absentes** de `pi5eme_db` :
  - 11 tables marchés et portefeuille : `instruments`, `quotes`, `price_bars`, `intraday_ticks`, `watchlist_items`, `portfolios`, `positions`, `portfolio_transactions`, `portfolio_snapshots`, `cash_reservations`, `allocation_targets`. Elles n'avaient jamais été créées dans la base principale.
  - 6 tables trading : `trading_orders`, `trading_fills`, `trading_audit`, `trading_liquidity`, `trading_control`, `trading_currency_rates`.
- **0 colonne manquante** dans les 43 tables existantes (Learning, users…).
- Le script est additif et idempotent (`CREATE TABLE IF NOT EXISTS`) : aucune table existante n'est modifiée et aucune donnée n'est touchée.
- `instruments.asset_class` stocke l'ordinal de l'enum. `CURRENCY` et `COMMODITY` sont ajoutés à la fin, donc aucune migration de données n'est nécessaire.

**Statut : NON appliqué sur `pi5eme_db`.** Attention : avec `ddl-auto=update`, le premier démarrage sur cette base créerait ces tables automatiquement. Il faut sauvegarder la base avant.

## Validation (2026-12-07)

| Contrôle | Résultat |
|---|---|
| `mvnw clean verify` (H2 en mémoire) | **267 tests : 267 réussis, 0 échec, 0 erreur, 0 ignoré** ; jar construit |
| Démarrage sur MySQL de test vide `tradefy_it_fresh` (`ddl-auto=create`) | OK (9,7 s), toutes les entités créées sous MariaDB 10.4 |
| Script appliqué 2 fois sur `tradefy_it_migration` (copie de la **structure** de `pi5eme_db`, sans données) | OK, idempotent |
| Démarrage sur cette base en `ddl-auto=validate` | OK : schéma conforme aux entités |
| Tests REST (auth, refresh, droits admin, marchés, portefeuille, ordres MARKET/LIMIT, annulation, idempotence, carnet, prévision ML, Learning, Coach IA vocal, CO-OP) | **38 / 38** |
| Tests WebSocket STOMP (`/ws` avec et sans JWT, cotations temps réel, `/ws-coop`, invitation de matchmaking, duel 2v2, refus des non-membres) | **15 / 15** |
| Contraintes SQL (dans des transactions annulées) | `execution_id` en double rejeté, plusieurs NULL acceptés ; `uk_order_owner_key` en double rejeté ; clés étrangères vers un portefeuille inexistant rejetées ; un seul portefeuille par utilisateur |

Les tables trading référencent `user_id` et `order_id` sans clé étrangère : c'est la conception d'origine des collègues, conservée.

## Sécurité : secrets à renouveler

Le commit `e1ab2a7` (commit initial, déjà publié sur GitHub) contient en clair, dans `src/main/resources/application.properties` :

1. **L'URL, l'utilisateur et le mot de passe d'une base PostgreSQL Neon.** Il faut changer le mot de passe dans la console Neon, ou supprimer cette base si elle ne sert plus.
2. **Un secret JWT (`app.jwt.secret`).** Il ne doit plus jamais être utilisé.

Notre `application.properties` actuel contient aussi une **valeur par défaut** de `JWT_SECRET`. En production, il faut définir la variable d'environnement `JWT_SECRET` avec une valeur forte et unique.

Aucune de ces valeurs n'a été reprise dans l'intégration. Les valeurs sont volontairement absentes de ce document. Supprimer ces secrets de l'historique Git demanderait une réécriture d'historique ; ce n'est pas fait ici, la mesure efficace étant de les renouveler.

## À faire côté frontend

Le client STOMP des collègues (`stomp.service.ts`) se connecte à `/ws` **sans** JWT. Il faudra ajouter `connectHeaders: { Authorization: 'Bearer <token>' }`, sinon la connexion est refusée par l'intercepteur STOMP.
