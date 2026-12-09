-- =====================================================================
-- Tradefy - Integration Trading / Marches / Portefeuille - MySQL / MariaDB
-- Branche : feature/integration-trading-back
--
-- STATUT : NON APPLIQUE sur la base principale. A executer seulement apres
-- validation et sauvegarde (mysqldump pi5eme_db > sauvegarde.sql).
--
-- Genere a partir du DDL exact produit par Hibernate 6.5 (MariaDBDialect) pour
-- les entites de la branche integree, puis compare a la structure de pi5eme_db :
--   * 17 tables absentes de pi5eme_db (11 marches/portefeuille + 6 trading_*)
--   * 0 colonne manquante dans les 43 tables existantes (Learning, users, ...)
--
-- Script purement ADDITIF et idempotent (CREATE TABLE IF NOT EXISTS) :
-- aucune table existante n'est modifiee, aucune donnee n'est touchee.
--
-- Valide le 2026-12-07 sur une base de test isolee (copie de la STRUCTURE de
-- pi5eme_db, sans donnees) : application du script, puis demarrage du backend
-- en spring.jpa.hibernate.ddl-auto=validate (voir docs/INTEGRATION_TRADING.md).
--
-- instruments.asset_class stocke l'ordinal de l'enum AssetClass ; CURRENCY(3)
-- et COMMODITY(4) sont ajoutes en fin d'enum : pas de migration de donnees.
-- =====================================================================

SET @OLD_FOREIGN_KEY_CHECKS = @@FOREIGN_KEY_CHECKS;
SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE IF NOT EXISTS `allocation_targets` (
  `target_percent` decimal(9,4) NOT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `portfolio_id` bigint(20) NOT NULL,
  `target_key` varchar(60) NOT NULL,
  `type` enum('INSTRUMENT','SECTOR') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKj7pk4vwf5ytld4mhb1952sy6i` (`portfolio_id`,`type`,`target_key`),
  CONSTRAINT `FKqn2p2vvtw7pixt0yxniwhcpuw` FOREIGN KEY (`portfolio_id`) REFERENCES `portfolios` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `cash_reservations` (
  `limit_price` decimal(19,3) DEFAULT NULL,
  `reserved_amount` decimal(19,3) NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `portfolio_id` bigint(20) NOT NULL,
  `remaining_quantity` bigint(20) DEFAULT NULL,
  `reserved_quantity` bigint(20) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `ticker` varchar(20) NOT NULL,
  `order_id` varchar(255) NOT NULL,
  `side` enum('BUY','SELL') NOT NULL,
  `status` enum('ACTIVE','CONSUMED','RELEASED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK7cx2hxam5y9mqtx8tmr54dere` (`order_id`),
  KEY `FKnwafj51w1m40am1d5vdoojqd3` (`portfolio_id`),
  CONSTRAINT `FKnwafj51w1m40am1d5vdoojqd3` FOREIGN KEY (`portfolio_id`) REFERENCES `portfolios` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `instruments` (
  `active` bit(1) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `val_group` varchar(5) DEFAULT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `updated_at` datetime(6) DEFAULT NULL,
  `isin` varchar(12) NOT NULL,
  `ticker` varchar(20) NOT NULL,
  `sector` varchar(60) DEFAULT NULL,
  `arab_name` varchar(120) DEFAULT NULL,
  `name` varchar(120) NOT NULL,
  `asset_class` enum('BOND','COMMODITY','CURRENCY','EQUITY','INDEX') NOT NULL,
  `market` enum('BVMT') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK3x35ght6x9ig4xvo2gn20658` (`isin`),
  UNIQUE KEY `UKs5d2merdvdnl4fp3e9p30l7r5` (`ticker`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `intraday_ticks` (
  `price` decimal(19,3) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `instrument_id` bigint(20) NOT NULL,
  `tick_time` datetime(6) NOT NULL,
  `volume` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_tick_instrument_time` (`instrument_id`,`tick_time`),
  CONSTRAINT `FK65wv9eyj787hf0erqs2n14j1p` FOREIGN KEY (`instrument_id`) REFERENCES `instruments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `portfolio_snapshots` (
  `cash` decimal(19,3) DEFAULT NULL,
  `cumulative_return_pct` decimal(9,4) DEFAULT NULL,
  `daily_return_pct` decimal(9,4) DEFAULT NULL,
  `market_value` decimal(19,3) DEFAULT NULL,
  `net_contributions` decimal(19,3) DEFAULT NULL,
  `net_flow` decimal(19,3) DEFAULT NULL,
  `snapshot_date` date NOT NULL,
  `total_value` decimal(19,3) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `portfolio_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKegcq9gqnrkc53lt30kumv3p4a` (`portfolio_id`,`snapshot_date`),
  CONSTRAINT `FK18lhaehr20wjpjref6b7eghk` FOREIGN KEY (`portfolio_id`) REFERENCES `portfolios` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `portfolio_transactions` (
  `cash_balance_after` decimal(19,3) NOT NULL,
  `fee` decimal(19,3) NOT NULL,
  `gross_amount` decimal(19,3) NOT NULL,
  `net_amount` decimal(19,3) NOT NULL,
  `price` decimal(19,3) DEFAULT NULL,
  `realized_pnl` decimal(19,3) DEFAULT NULL,
  `executed_at` datetime(6) NOT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `portfolio_id` bigint(20) NOT NULL,
  `quantity` bigint(20) DEFAULT NULL,
  `ticker` varchar(20) DEFAULT NULL,
  `execution_id` varchar(255) DEFAULT NULL,
  `note` varchar(255) DEFAULT NULL,
  `order_id` varchar(255) DEFAULT NULL,
  `type` enum('BUY','DEPOSIT','INITIAL_DEPOSIT','RESET','SELL','WITHDRAWAL') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK1yrp61ma1a30lvv4slvr3wq2g` (`execution_id`),
  KEY `idx_ptx_portfolio_time` (`portfolio_id`,`executed_at`),
  CONSTRAINT `FK4p31v7t6wgnx2qgx8o9f9rpax` FOREIGN KEY (`portfolio_id`) REFERENCES `portfolios` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `portfolios` (
  `base_currency` varchar(3) NOT NULL,
  `cash_balance` decimal(19,3) NOT NULL,
  `initial_capital` decimal(19,3) NOT NULL,
  `net_contributions` decimal(19,3) NOT NULL,
  `realized_pnl` decimal(19,3) NOT NULL,
  `reserved_cash` decimal(19,3) NOT NULL,
  `total_fees` decimal(19,3) NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `updated_at` datetime(6) DEFAULT NULL,
  `user_id` bigint(20) NOT NULL,
  `version` bigint(20) DEFAULT NULL,
  `name` varchar(100) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK3pln4w3xki4pnsefe063ioh27` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `positions` (
  `avg_cost` decimal(19,6) NOT NULL,
  `realized_pnl` decimal(19,3) NOT NULL,
  `total_cost` decimal(19,3) NOT NULL,
  `closed_at` datetime(6) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `opened_at` datetime(6) DEFAULT NULL,
  `portfolio_id` bigint(20) NOT NULL,
  `quantity` bigint(20) NOT NULL,
  `reserved_quantity` bigint(20) NOT NULL,
  `ticker` varchar(20) NOT NULL,
  `status` enum('CLOSED','OPEN') NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKms4haks2ylos5ml3r4h4i9imv` (`portfolio_id`),
  CONSTRAINT `FKms4haks2ylos5ml3r4h4i9imv` FOREIGN KEY (`portfolio_id`) REFERENCES `portfolios` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `price_bars` (
  `bar_date` date NOT NULL,
  `close_price` decimal(19,3) DEFAULT NULL,
  `high_price` decimal(19,3) DEFAULT NULL,
  `low_price` decimal(19,3) DEFAULT NULL,
  `open_price` decimal(19,3) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `instrument_id` bigint(20) NOT NULL,
  `volume` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKsycnfedil489tn81i3d7et5qr` (`instrument_id`,`bar_date`),
  CONSTRAINT `FKth29fvf67ibnno46eksdbvt3k` FOREIGN KEY (`instrument_id`) REFERENCES `instruments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `quotes` (
  `ask` decimal(19,3) DEFAULT NULL,
  `bid` decimal(19,3) DEFAULT NULL,
  `change_percent` decimal(9,4) DEFAULT NULL,
  `high_price` decimal(19,3) DEFAULT NULL,
  `last_price` decimal(19,3) DEFAULT NULL,
  `low_price` decimal(19,3) DEFAULT NULL,
  `lower_limit` decimal(19,3) DEFAULT NULL,
  `open_price` decimal(19,3) DEFAULT NULL,
  `previous_close` decimal(19,3) DEFAULT NULL,
  `quote_time` time(6) DEFAULT NULL,
  `session_date` date DEFAULT NULL,
  `turnover` decimal(19,3) DEFAULT NULL,
  `upper_limit` decimal(19,3) DEFAULT NULL,
  `ask_qty` bigint(20) NOT NULL,
  `bid_qty` bigint(20) NOT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `instrument_id` bigint(20) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `volume` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKpkgih7m6fbq5ji4wpjgfxigi6` (`instrument_id`),
  CONSTRAINT `FK51krt0xqyfaam1o3034dpn6lp` FOREIGN KEY (`instrument_id`) REFERENCES `instruments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_audit` (
  `actor_id` bigint(20) DEFAULT NULL,
  `at` datetime(6) NOT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `user_id` bigint(20) NOT NULL,
  `order_id` varchar(36) NOT NULL,
  `reason` varchar(512) NOT NULL,
  `previous_status` enum('CANCELLED','EXPIRED','FILLED','PARTIALLY_FILLED','PENDING','REJECTED') DEFAULT NULL,
  `status` enum('CANCELLED','EXPIRED','FILLED','PARTIALLY_FILLED','PENDING','REJECTED') DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_audit_owner` (`user_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_control` (
  `paused` bit(1) NOT NULL,
  `changed_at` datetime(6) DEFAULT NULL,
  `changed_by` bigint(20) DEFAULT NULL,
  `id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_currency_rates` (
  `code` varchar(3) NOT NULL,
  `previous_rate` decimal(19,6) DEFAULT NULL,
  `rate` decimal(19,6) NOT NULL,
  `published_at` datetime(6) NOT NULL,
  PRIMARY KEY (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_fills` (
  `fee` decimal(19,3) NOT NULL,
  `price` decimal(19,3) NOT NULL,
  `executed_at` datetime(6) NOT NULL,
  `quantity` bigint(20) NOT NULL,
  `id` varchar(36) NOT NULL,
  `order_id` varchar(36) NOT NULL,
  `quote_key` varchar(64) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_fill_order` (`order_id`,`executed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_liquidity` (
  `bought` bigint(20) NOT NULL,
  `sold` bigint(20) NOT NULL,
  `source_at` datetime(6) DEFAULT NULL,
  `ticker` varchar(20) NOT NULL,
  `id` varchar(64) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `trading_orders` (
  `average_price` decimal(19,6) DEFAULT NULL,
  `limit_price` decimal(19,3) DEFAULT NULL,
  `price_collar` decimal(19,3) DEFAULT NULL,
  `stop_price` decimal(19,3) DEFAULT NULL,
  `stop_triggered` bit(1) NOT NULL,
  `take_profit_price` decimal(19,3) DEFAULT NULL,
  `total_fees` decimal(19,3) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `expires_at` datetime(6) DEFAULT NULL,
  `filled_quantity` bigint(20) NOT NULL,
  `quantity` bigint(20) NOT NULL,
  `updated_at` datetime(6) DEFAULT NULL,
  `user_id` bigint(20) NOT NULL,
  `version` bigint(20) DEFAULT NULL,
  `exit_leg` varchar(20) DEFAULT NULL,
  `ticker` varchar(20) NOT NULL,
  `id` varchar(36) NOT NULL,
  `replaces_order_id` varchar(36) DEFAULT NULL,
  `fingerprint` varchar(64) NOT NULL,
  `idempotency_key` varchar(128) NOT NULL,
  `reason` varchar(512) DEFAULT NULL,
  `side` enum('BUY','SELL') NOT NULL,
  `status` enum('CANCELLED','EXPIRED','FILLED','PARTIALLY_FILLED','PENDING','REJECTED') NOT NULL,
  `time_in_force` enum('DAY','GTC') NOT NULL,
  `type` enum('LIMIT','MARKET','PROTECTION') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_order_owner_key` (`user_id`,`idempotency_key`),
  KEY `idx_order_owner_time` (`user_id`,`created_at`),
  KEY `idx_order_pending` (`ticker`,`status`,`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `watchlist_items` (
  `added_at` datetime(6) DEFAULT NULL,
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `instrument_id` bigint(20) NOT NULL,
  `user_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKfnbfka31nnr3kr6dt3hbr8ir1` (`user_id`,`instrument_id`),
  KEY `FK8fek2hqhkq32h1ypgky5lvm40` (`instrument_id`),
  CONSTRAINT `FK8fek2hqhkq32h1ypgky5lvm40` FOREIGN KEY (`instrument_id`) REFERENCES `instruments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

SET FOREIGN_KEY_CHECKS = @OLD_FOREIGN_KEY_CHECKS;
