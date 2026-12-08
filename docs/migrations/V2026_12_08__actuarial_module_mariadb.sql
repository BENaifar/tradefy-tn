-- =====================================================================
-- Tradefy - Actuarial module (insurance pricing, portfolio, reserves)
-- Target: MySQL 8 / MariaDB 10.4+ (InnoDB, utf8mb4)
--
-- Adds the 5 tables used by the Actuarial module. Existing tables are
-- NOT modified. The script is idempotent (CREATE TABLE IF NOT EXISTS)
-- and can be replayed safely.
--
-- Generated from the JPA entities (Hibernate) on an isolated copy of the
-- test database, then checked with spring.jpa.hibernate.ddl-auto=validate.
--
-- Apply on the TEST database only (tradefy_it_demo) unless the owner
-- explicitly authorises another database:
--   mysql -uroot tradefy_it_demo < V2026_12_08__actuarial_module_mariadb.sql
--
-- The default product ("Assurance Auto", AUTO, loading 25 %) is created at
-- application start-up by ActuarialDataInitializer when the table is empty.
-- =====================================================================

CREATE TABLE IF NOT EXISTS `insurance_products` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `actif` bit(1) NOT NULL,
  `chargement` double NOT NULL,
  `nom` varchar(100) NOT NULL,
  `type` enum('AUTO','SANTE') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_insurance_products_nom` (`nom`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `actuarial_simulations` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `chargement` double NOT NULL,
  `cout_par_sinistre` double NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `devise` varchar(10) NOT NULL,
  `frequence_annuelle` double NOT NULL,
  `inputs_json` text NOT NULL,
  `marge` double NOT NULL,
  `model_version` varchar(60) NOT NULL,
  `prime_commerciale` double NOT NULL,
  `prime_pure` double NOT NULL,
  `probabilite_sinistre` double NOT NULL,
  `strategie` enum('AGRESSIVE','CONSERVATRICE','NEUTRE') DEFAULT NULL,
  `tarif_reference` double NOT NULL,
  `product_id` bigint(20) NOT NULL,
  `user_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_actuarial_simulations_product` (`product_id`),
  KEY `idx_actuarial_simulations_user` (`user_id`),
  CONSTRAINT `fk_actuarial_simulations_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_actuarial_simulations_product` FOREIGN KEY (`product_id`) REFERENCES `insurance_products` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `insurance_portfolios` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `chargement` double NOT NULL,
  `combined_ratio` double NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `devise` varchar(10) NOT NULL,
  `graine` bigint(20) NOT NULL,
  `loss_ratio` double NOT NULL,
  `marge_technique` double NOT NULL,
  `model_version` varchar(60) NOT NULL,
  `nb_contrats` int(11) NOT NULL,
  `nb_sous_tarifes` int(11) NOT NULL,
  `nom` varchar(120) NOT NULL,
  `prime_pure_attendue` double NOT NULL,
  `primes_facturees` double NOT NULL,
  `ratio_frais` double NOT NULL,
  `result_json` longtext NOT NULL,
  `sinistres_simules` double NOT NULL,
  `strategie` enum('AGRESSIVE','CONSERVATRICE','NEUTRE') NOT NULL,
  `tarification` varchar(10) DEFAULT NULL,
  `product_id` bigint(20) NOT NULL,
  `user_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_insurance_portfolios_product` (`product_id`),
  KEY `idx_insurance_portfolios_user` (`user_id`),
  CONSTRAINT `fk_insurance_portfolios_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `fk_insurance_portfolios_product` FOREIGN KEY (`product_id`) REFERENCES `insurance_products` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `reserve_simulations` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) DEFAULT NULL,
  `erreur_type_totale` double DEFAULT NULL,
  `inputs_json` text NOT NULL,
  `methode` varchar(30) NOT NULL,
  `reserve_totale` double NOT NULL,
  `result_json` text NOT NULL,
  `user_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_reserve_simulations_user` (`user_id`),
  CONSTRAINT `fk_reserve_simulations_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- reserve_simulation_id is a plain reference column in the entity (no JPA
-- relation), so no foreign key is declared, exactly as in the original module.
CREATE TABLE IF NOT EXISTS `reserve_investments` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `cash_residuel_tnd` double NOT NULL,
  `created_at` datetime(6) DEFAULT NULL,
  `frais_tnd` double NOT NULL,
  `lignes_json` longtext NOT NULL,
  `montant_eur` double NOT NULL,
  `montant_tnd` double NOT NULL,
  `reserve_simulation_id` bigint(20) DEFAULT NULL,
  `taux_change` double NOT NULL,
  `user_id` bigint(20) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_reserve_investments_user` (`user_id`),
  CONSTRAINT `fk_reserve_investments_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
