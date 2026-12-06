# Trading Academy (Module d'Apprentissage & Salle de Marché) - Backend

Module backend complet développé sous **Spring Boot 3.3.1 (Java 17/21)** pour la simulation de trading et la formation professionnelle en salle de marché.

---

## 1. Vue d'Ensemble de l'Architecture

### A. Modèle Réduit aux 8 Entités Strictes
Conformément aux exigences de conception, le module repose sur **exactement 8 entités relationnelles** sans aucune colonne JSON et avec **3 clés étrangères vers `users(id)`** avec suppression en cascade :

| # | Entité | Table BD | Rôle Métier |
|---|---|---|---|
| 1 | `LearningPath` | `learning_paths` | Parcours certifiants (ex: Fondations de Salle de Marché). |
| 2 | `Course` | `learning_courses` | Cours ordonnés avec position de déblocage séquentiel et `SkillCategory`. |
| 3 | `Lesson` | `learning_lessons` | Contenu de formation (texte, vidéo, ressources PDF). |
| 4 | `Quiz` | `learning_quizzes` | Quiz de validation associé à un cours (passingScore en BigDecimal). |
| 5 | `Question` | `learning_questions` | Questions à choix multiples (colonnes plates optionA à D, correctOption enum). |
| 6 | `Enrollment` | `learning_enrollments` | Inscription de l'utilisateur (**FK User**, table de jointure `completedLessons`). |
| 7 | `QuizAttempt` | `learning_quiz_attempts` | Tentative avec timer serveur (`expiresAt`), seed et collection d'ordres/réponses. (**FK User**). |
| 8 | `ScenarioSession` | `learning_scenario_sessions` | Session de trading en direct avec solde, PnL, `@Version` et collection de décisions. (**FK User**). |

---

## 2. Les 7 Fonctionnalités Métier Opérationnelles

1. **Déblocage séquentiel des cours** : Le cours `N+1` n'est accessible que lorsque le quiz du cours `N` est validé (`score >= passingScore`).
2. **Calcul de progression en temps réel** : La progression d'un parcours (0 à 100%) est mise à jour instantanément à chaque leçon validée.
3. **Moteur d'évaluation anti-triche** : Les questions sont mélangées par seed déterministe ; `correctOption` n'est **JAMAIS** envoyée au client ; le serveur vérifie la limite de temps (`expiresAt`).
4. **Simulateur de salle de marché** : Le client n'envoie que son intention (`BUY`/`SELL`, quantité) ; le serveur applique le cours déterministe (généré par marche aléatoire et seed), déduit les commissions et recalcule le solde.
5. **Mark-to-Market et liquidation** : Lors de la clôture d'une session, toutes les positions ouvertes sont débouclées au cours courant pour calculer le PnL réel et le score de performance.
6. **Gamification dynamique (XP, Niveaux, Badges)** : XP accordé uniquement à la première validation d'une leçon ou réussite d'un quiz ; attribution dynamique des badges (FIRST_STEP, QUIZ_MASTER, RISK_MANAGER, etc.).
7. **Recommandations adaptatives explicables** : Analyse à la volée du radar de compétences pour recommander des cours ou exercices ciblés avec justification (`reason` et `factors`).

---

## 3. Comment Lancer et Tester le Backend

### Option A : Démarrage Local Autonome (Profil DEV - Base H2)
Permet de lancer le projet immédiatement sans avoir besoin de démarrer MySQL :
```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
```
- Serveur : `http://localhost:8085`
- Console H2 : `http://localhost:8085/h2-console` *(JDBC URL: `jdbc:h2:mem:pi5eme_dev`, User: `sa`, Mot de passe vide)*

### Option B : Démarrage avec MySQL (Profil Standard)
Lancez votre serveur MySQL (ex: via XAMPP ou service Windows sur le port 3306), puis :
```powershell
.\mvnw.cmd spring-boot:run
```
- Base de données : `pi5eme_db` (paramétrable via `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`).

---

## 4. Outils de Test et Démonstration Inclus

1. **Tableau de Bord Visuel** : Double-cliquez sur `dashboard.html` pour ouvrir la salle de marché interactive dans votre navigateur.
2. **Script de Test Automatisé** : Exécutez `.\test_learning_platform.ps1` dans PowerShell pour tester le cycle complet des endpoints.
3. **Collection Postman** : Importez `Trading_Academy_API.postman_collection.json` dans Postman (avec gestion automatique du Bearer Token JWT).
4. **Spécification OpenAPI 3.0** : Le contrat d'API complet est documenté dans `openapi.yaml`.

---

## 5. Exécution des Tests Unitaires & Intégration

Pour vérifier l'ensemble des 27 tests (Entités, Services métier et Contrôleurs REST) :
```powershell
.\mvnw.cmd test
```
Résultat : **27/27 tests validés (0 échec, 0 erreur)**.

