# 🎓 Trading Academy (Salle de Marché Virtuelle & Module d'Apprentissage) — Backend API

> **Statut du Projet :** **100% OPÉRATIONNEL & CERTIFIÉ**  
> **Stack Technique :** Spring Boot 3.3.1 (Java 17 / 21) | Spring Security (JWT) | Spring Data JPA | H2 (Dev) / MySQL (Prod)  
> **Couverture de Tests :** 77/77 tests automatisés Maven passants (`BUILD SUCCESS`)  
> **Conformité Architecturale :** Strictement **8 entités relationnelles JPA**, zéro colonne JSON non normalisée, 3 clés étrangères directes vers la table `users`.

---

## 📌 Sommaire
1. [Vue d'Ensemble & Objectifs du Projet](#1-vue-densemble--objectifs-du-projet)
2. [Architecture Relationnelle des 8 Entités JPA](#2-architecture-relationnelle-des-8-entités-jpa)
3. [Détail de Chaque Fonctionnalité Développée & Fonctionnement](#3-détail-de-chaque-fonctionnalité-développée--fonctionnement)
   - [A. Cursus Académique & Déblocage Séquentiel](#a-cursus-académique--déblocage-séquentiel)
   - [B. Fonctionnalités Coursera : Reprise, Checklist & Cahier d'Erreurs](#b-fonctionnalités-coursera--reprise-checklist--cahier-derreurs)
   - [C. Moteur d'Évaluation & Anti-Triche (Quiz & Questions)](#c-moteur-dévaluation--anti-triche-quiz--questions)
   - [D. Simulateur Salle de Marché & Exercices Pratiques](#d-simulateur-salle-de-marché--exercices-pratiques)
   - [E. Moteur de Recommandations Personnalisées (6 Règles)](#e-moteur-de-recommandations-personnalisées-6-règles)
   - [F. Défis Hebdomadaires de Trading (Weekly Challenges)](#f-défis-hebdomadaires-de-trading-weekly-challenges)
   - [G. Certification Professionnelle & Vérification Cryptographique](#g-certification-professionnelle--vérification-cryptographique)
   - [H. Back-Office Administrateur & Statistiques Cockpit](#h-back-office-administrateur--statistiques-cockpit)
4. [Répertoire Exhaustif des Endpoints de l'API REST](#4-répertoire-exhaustif-des-endpoints-de-lapi-rest)
5. [Comptes de Démonstration & Identifiants](#5-comptes-de-démonstration--identifiants)
6. [Guide de Démarrage & Outils de Test](#6-guide-de-démarrage--outils-de-test)

---

## 1. Vue d'Ensemble & Objectifs du Projet

Le module **Trading Academy** est le cœur pédagogique et de simulation financière de la plateforme. Il transforme l'apprentissage du trading en un cursus rigoureux, professionnalisant et certifiant :
* **Apprentissage Actif & Pratique :** Pas de simple lecture passive. L'étudiant alterne entre fiches de cours synthétiques (A4), quiz de validation anti-triche et scénarios immersifs de trading (gestion du carnet d'ordres, crise de liquidité, annonces macro-économiques).
* **Parcours Séquentiel Maîtrisé :** Inspiré des plus grandes plateformes d'e-learning (Coursera, edX), le passage au cours suivant exige la réussite prouvée du cours précédent.
* **Architecture Propre & Conforme :** Respect strict de la modélisation relationnelle imposée : 8 entités JPA, aucune modification des entités `User` ou `Auth` existantes, intégrité référentielle garantie avec suppression en cascade.

---

## 2. Architecture Relationnelle des 8 Entités JPA

Le module repose sur exactement **8 entités JPA**, validé par le test `LearningModuleExactEightEntitiesTest` :

```mermaid
erDiagram
    LearningPath ||--o{ Course : "contient (path_id)"
    Course ||--o{ Lesson : "contient (course_id)"
    Course ||--o| Quiz : "1-to-1 evaluation (course_id)"
    Quiz ||--o{ Question : "banque de questions (quiz_id)"
    User ||--o{ Enrollment : "FK 1 (user_id)"
    LearningPath ||--o{ Enrollment : "inscrits a (path_id)"
    Enrollment }o--o{ Lesson : "completedLessons (ManyToMany)"
    User ||--o{ QuizAttempt : "FK 2 (user_id)"
    Quiz ||--o{ QuizAttempt : "evaluations (quiz_id)"
    QuizAttempt ||--o{ QuizAttemptAnswer : "ElementCollection (answers)"
    User ||--o{ ScenarioSession : "FK 3 (user_id)"
    ScenarioSession ||--o{ ScenarioSessionDecision : "ElementCollection (decisions)"
```

### Récapitulatif des Entités :
| # | Entité Java | Table Base de Données | Rôle & Responsabilité |
|---|---|---|---|
| 1 | `LearningPath` | `learning_paths` | Cursus de formation (ex: *Trading Academy : Fondations de Salle de Marché*), difficulté, statut de publication (`DRAFT`, `PUBLISHED`, `ARCHIVED`). |
| 2 | `Course` | `learning_courses` | Modules ordonnés par `position` (1, 2, 3...) rattachés à une compétence (`SkillCategory`). |
| 3 | `Lesson` | `learning_lessons` | Unités d'apprentissage ordonnées contenant le texte pédagogique officiel et ressources. |
| 4 | `Quiz` | `learning_quizzes` | Examen de fin de cours avec seuil de réussite (`passingScore = 70.00%`) et durée chrono. |
| 5 | `Question` | `learning_questions` | Questions QCM avec 4 options plates (A, B, C, D), bonne réponse (`correctOption`) et explication pédagogique. |
| 6 | `Enrollment` | `learning_enrollments` | Inscription de l'étudiant (**FK 1 vers `users`**), progression calculée (0-100%) et suivi des leçons validées. |
| 7 | `QuizAttempt` | `learning_quiz_attempts` | Tentative d'examen (**FK 2 vers `users`**), timer serveur (`expiresAt`), statut (`PASSED`, `FAILED`), score et réponses enregistrées. |
| 8 | `ScenarioSession` | `learning_scenario_sessions` | Simulation pratique de trading (**FK 3 vers `users`**), capital virtuel, PnL, statut (`IN_PROGRESS`, `COMPLETED`, `ABANDONED`) et décisions prises. |

---

## 3. Détail de Chaque Fonctionnalité Développée & Fonctionnement

### A. Cursus Académique & Déblocage Séquentiel
* **Comment ça marche :**
  1. L'étudiant s'inscrit au parcours via `POST /api/learning/paths/{id}/enroll`.
  2. Le **Cours #1** est débloqué d'office. Les cours #2, #3, etc. sont verrouillés par un cadenas.
  3. L'étudiant valide les leçons une à une via `POST /api/learning/lessons/{id}/complete`. Chaque leçon lui accorde **+50 XP** (attribué une seule fois).
  4. La progression globale du parcours (0 à 100%) est recalculée dynamiquement en base de données.
  5. Une fois toutes les leçons du Cours #1 complétées, le Quiz du Cours #1 devient accessible.
  6. Dès que l'étudiant réussit le Quiz du Cours #1 (score $\ge 70\%$), le **Cours #2 est déverrouillé automatiquement**.
* **Support PDF Officiel :**
  * À la demande de l'équipe pédagogique, les composants vidéo MP4 externes ont été éliminés au profit d'un lecteur de synthèse PDF multi-pages A4 (généré au format standard avec possibilité d'impression et de téléchargement).

---

### B. Fonctionnalités Coursera : Reprise, Checklist & Cahier d'Erreurs

Pour offrir une expérience digne des standards internationaux (Coursera / edX), 4 fonctionnalités avancées ont été intégrées :

1. **Reprise Automatique en 1 Clic (`GET /api/learning/me/resume`) :**
   * *Principe :* L'étudiant ne perd jamais le fil de sa formation.
   * *Fonctionnement :* L'API analyse l'historique et renvoie la prochaine action exacte à effectuer :
     * Soit la prochaine leçon non lue du cours en cours,
     * Soit le quiz à passer si les leçons sont terminées,
     * Soit l'exercice de simulation pratique à réaliser,
     * Soit le certificat si le cursus est achevé.
2. **Checklist Pédagogique du Cours (`GET /api/learning/courses/{id}`) :**
   * *Principe :* L'étudiant sait exactement ce qu'il lui reste à faire pour valider le cours.
   * *Fonctionnement :* Renvoie une structure détaillée avec les booléens de complétion : leçons validées, quiz réussi, exercice complété, et statut de déblocage par rapport au cours précédent.
3. **Cahier d'Erreurs & Révisions Ciblées (`GET /api/learning/me/mistakes`) :**
   * *Principe :* Transformer les erreurs en opportunités d'apprentissage.
   * *Fonctionnement :* Répertorie toutes les questions où l'étudiant a échoué lors de ses derniers quiz. Pour chaque question, l'API fournit l'énoncé, la compétence ciblée, la mauvaise réponse donnée, la bonne réponse et l'**explication pédagogique détaillée**.
4. **Radar de Maîtrise des Compétences (`GET /api/learning/me/skills`) :**
   * *Principe :* Évaluation dynamique du niveau de l'apprenant par domaine de finance de marché.
   * *Formule :* Calcul pondéré avec coefficient de récence (les quiz récents pèsent plus lourd que les anciens).
   * *Niveaux :* `< 50%` = **WEAK** (Faible), `50% à 74%` = **AVERAGE** (Intermédiaire), `≥ 75%` = **MASTERED** (Maîtrisé).

---

### C. Moteur d'Évaluation & Anti-Triche (Quiz & Questions)
* **Comment ça marche :**
  1. L'étudiant démarre le quiz via `POST /api/learning/quizzes/{id}/start`.
  2. Le serveur initialise une tentative (`QuizAttempt`) et fixe une date d'expiration stricte (`expiresAt = now + duration`).
  3. Les questions sont mélangées. La bonne réponse (`correctOption`) n'est **JAMAIS** transmise au navigateur client.
  4. L'étudiant soumet ses réponses via `POST /api/learning/quizzes/attempts/{id}/submit`.
  5. Le serveur vérifie que la soumission n'a pas dépassé le timer (`expiresAt`). Tout dépassement entraîne un rejet anti-triche.
  6. Le score est calculé : si $\ge 70\%$, le statut passe à `PASSED` et l'étudiant reçoit un gain de **+150 XP**.

---

### D. Simulateur Salle de Marché & Exercices Pratiques
* **Rôle :** Mettre l'apprenant en situation réelle de trading sur carnet d'ordres sans risquer d'argent réel.
* **Cycle de vie d'une simulation :**
  1. **Démarrage (`POST /api/learning/scenarios/start`) :**
     * Initialise une session en base avec statut `IN_PROGRESS` et attribue un capital virtuel (ex: 50 000 €).
     * Si une session était déjà active sur ce scénario, le système détecte le conflit (409) et permet soit de la reprendre, soit de l'abandonner proprement via `POST /sessions/{id}/abandon`.
  2. **Déroulement par Étapes (`GET /sessions/{id}/current-step` et `POST /sessions/{id}/decisions`) :**
     * Le serveur présente une situation de marché réelle (ex: *« Test d'une résistance majeure à 1.0850 avec fort volume vendeur au carnet... »*).
     * L'apprenant choisit son ordre (Acheter avec Stop-Loss, Attendre la confirmation, ou Vendre).
     * Le serveur met à jour le solde virtuel du portefeuille et consigne la décision avec le score de risque encouru.
  3. **Clôture & Algorithme de Notation (`POST /sessions/{id}/complete`) :**
     * Le `ScenarioScoringEngine` analyse les choix de trading selon 3 piliers :
       * **Discipline & Règles Pédagogiques (40%) :** Absence de FOMO, patience sur cassure,
       * **Gestion du Risque / Money Management (30%) :** Utilisation systématique de Stop-Loss, taille de position $\le 2\%$,
       * **Performance Financière / PnL (30%) :** Profit ou perte net dégagé.
     * Si le score final est $\ge 70\%$, l'exercice est validé (`PASSED`) et crédite **+150 XP**.

---

### E. Moteur de Recommandations Personnalisées (6 Règles)
L'endpoint `GET /api/learning/me/recommendations` applique 6 règles déterministes ordonnées par priorité :
* **R1 (Priorité 1) :** Compétence `< 50%` et cours correspondant **non terminé** $\rightarrow$ Recommande de suivre ce cours.
* **R2 (Priorité 2) :** Compétence `< 50%` alors que le cours est **déjà validé** $\rightarrow$ Recommande de repasser le quiz pour réviser.
* **R3 (Priorité 3) :** Risque moyen `> 70%` ou vente panique détectée en simulation $\rightarrow$ Recommande l'exercice pratique de calibrage du risque (`EXERCISE_RISK_SIZING`).
* **R4 (Priorité 4) :** Compétence `≥ 50%` mais simulation pratique jamais jouée $\rightarrow$ Recommande de consolider avec l'exercice de marché.
* **R5 (Priorité 5) :** Toutes les compétences sont `≥ 75%` (Mastered) $\rightarrow$ Recommande un scénario avancé de haute volatilité (`SIMULATION_FLASH_CRASH`).
* **R6 (Priorité 6) :** Nouvel apprenant sans aucune activité $\rightarrow$ Recommande le premier cours introductif.

---

### F. Défis Hebdomadaires de Trading (Weekly Challenges)
* **Principe :** Stimulation compétitive et émulation collective.
* **Fonctionnement :**
  * Découpage automatique par semaine calendaire ISO (du lundi 00h00 au dimanche 23h59).
  * Un scénario de marché officiel est mis au défi chaque semaine (`GET /api/learning/challenges`).
  * Tous les apprenants ayant complété ce scénario pendant la semaine sont classés sur le Leaderboard (`GET /api/learning/challenges/{code}/leaderboard`).
  * Récompenses accordées aux meilleurs traders : **+100 XP** (1er), **+60 XP** (2ème), **+30 XP** (3ème).

---

### G. Certification Professionnelle & Vérification Cryptographique
* **Conditions d'attribution :**
  1. $100\%$ des leçons du parcours validées,
  2. Tous les quiz de fin de cours réussis avec un score $\ge 70\%$,
  3. Tous les exercices pratiques du simulateur de marché validés.
* **Génération du Certificat (`GET /api/learning/paths/{id}/certificate`) :**
  * Calcule le score global moyen de l'étudiant.
  * Génère un code de vérification cryptographique unique (SHA-256 tronqué, ex: `CERT-FD82A1-90`).
  * Attribue le statut `CERTIFIED` et le badge officiel.
* **Vérification Publique (`GET /api/learning/certificates/verify/{hash}`) :**
  * N'importe quel recruteur ou tiers peut vérifier l'authenticité du certificat en fournissant le code, sans aucune donnée privée divulguée (RGPD conforme).

---

### H. Back-Office Administrateur & Statistiques Cockpit
Réservé aux utilisateurs ayant le rôle `ROLE_ADMIN` (`GET /api/admin/learning/stats`) :
* **Tableau de Bord Exécutif :**
  * Métriques apprenants : total des inscrits, actifs sur 7 jours, nouveaux inscrits sur 7 jours.
  * Taux de complétion global et nombre d'étudiants certifiés.
  * Taux moyen de réussite aux quiz et volume d'évaluations passées.
  * Moyenne de points XP par apprenant.
* **Diagnostic Pédagogique (Top 5 Questions Échouées) :**
  * Identification immédiate des questions enregistrant le plus fort taux d'échec (`missRate`), permettant aux formateurs d'ajuster leurs supports de cours.
* **Matrice de Progression des Cours :**
  * Taux d'avancement des leçons et taux de réussite au quiz pour chaque module.
* **Supervision Pratique Salle de Marché :**
  * Sessions complétées vs sessions abandonnées, taux de rétention des traders, pass rate par scénario.
* **Pyramide des Talents & Répartition des Niveaux XP :**
  * Distribution visuelle des apprenants par palier (Niveau 1 Débutant à Niveau 5 Maître de Marché).
* **Supervision Intégrale sans Restriction :**
  * Dans l'onglet *Parcours & Cours*, l'administrateur dispose de boutons d'action pour **consulter et lire n'importe quelle leçon ou n'importe quel quiz** de n'importe quel cours, sans être soumis aux règles de verrouillage étudiant.

---

## 4. Répertoire Exhaustif des Endpoints de l'API REST

### A. Espace Apprenant (`/api/learning`) — `ROLE_USER` ou `ROLE_ADMIN`
| Méthode | Endpoint | Description |
|---|---|---|
| `GET` | `/api/learning/paths` | Lister les parcours d'apprentissage publiés |
| `GET` | `/api/learning/paths/{id}` | Consulter le détail d'un parcours avec progression |
| `POST` | `/api/learning/paths/{id}/enroll` | S'inscrire à un parcours d'apprentissage |
| `GET` | `/api/learning/courses/{id}` | Consulter un cours (checklist leçons, quiz, exercices) |
| `GET` | `/api/learning/lessons/{id}` | Consulter une leçon et son contenu pédagogique |
| `POST` | `/api/learning/lessons/{id}/complete` | Valider une leçon (+50 XP) |
| `GET` | `/api/learning/me/resume` | Reprise automatique intelligente (recommandation Coursera) |
| `GET` | `/api/learning/me/mistakes` | Cahier d'erreurs (questions échouées avec explications) |
| `GET` | `/api/learning/me/skills` | Radar de maîtrise des compétences (score pondéré) |
| `GET` | `/api/learning/me/recommendations` | Recommandations personnalisées adaptatives (6 règles) |
| `GET` | `/api/learning/leaderboard` | Classement général des apprenants par XP |
| `POST` | `/api/learning/quizzes/{id}/start` | Démarrer une tentative de quiz chrono anti-triche |
| `POST` | `/api/learning/quizzes/attempts/{id}/submit` | Soumettre les réponses du quiz et calculer le score |
| `GET` | `/api/learning/scenarios` | Consulter le catalogue des scénarios de marché |
| `POST` | `/api/learning/scenarios/start` | Démarrer une simulation pratique de marché |
| `GET` | `/api/learning/scenarios/sessions/{id}/current-step` | Obtenir la situation de l'étape de marché courante |
| `POST` | `/api/learning/scenarios/sessions/{id}/decisions` | Soumettre une décision de trading (ordre de bourse) |
| `POST` | `/api/learning/scenarios/sessions/{id}/complete` | Clôturer la simulation et calculer le score final |
| `POST` | `/api/learning/scenarios/sessions/{id}/abandon` | Abandonner une simulation en cours |
| `GET` | `/api/learning/challenges` | Consulter les défis de trading hebdomadaires |
| `GET` | `/api/learning/challenges/{code}/leaderboard` | Consulter le classement d'un défi hebdomadaire |
| `GET` | `/api/learning/paths/{id}/certificate` | Obtenir le certificat officiel de fin de formation |
| `GET` | `/api/learning/certificates/verify/{hash}` | Vérifier publiquement l'authenticité d'un diplôme |

### B. Espace Back-Office (`/api/admin/learning`) — `ROLE_ADMIN` Requis
| Méthode | Endpoint | Description |
|---|---|---|
| `GET` | `/api/admin/learning/stats` | Statistiques globales cockpit (KPIs, top échecs, XP, scénarios) |
| `GET` | `/api/admin/learning/stats/paths/{id}` | Statistiques approfondies sur un parcours précis |
| `GET` | `/api/admin/learning/paths` | Lister tous les parcours (Draft, Published, Archived) |
| `POST` | `/api/admin/learning/paths` | Créer un nouveau parcours de formation |
| `PUT` | `/api/admin/learning/paths/{id}` | Mettre à jour un parcours |
| `PATCH`| `/api/admin/learning/paths/{id}/publish` | Publier officiellement un parcours |
| `PATCH`| `/api/admin/learning/paths/{id}/unpublish`| Dé-publier un parcours (repasse en Draft) |
| `PATCH`| `/api/admin/learning/paths/{id}/archive`  | Archiver un parcours (conserve l'historique) |
| `DELETE`| `/api/admin/learning/paths/{id}` | Supprimer un parcours non utilisé |
| `GET` | `/api/admin/learning/courses/{id}/lessons` | Consulter toutes les leçons d'un cours (accès superviseur) |
| `GET` | `/api/admin/learning/courses/{id}/quiz` | Consulter le quiz et les réponses d'un cours |
| `POST` | `/api/admin/learning/courses` | Ajouter un cours dans un parcours |
| `PUT` | `/api/admin/learning/courses/{id}` | Modifier un cours existant |
| `PUT` | `/api/admin/learning/paths/{pathId}/courses/reorder` | Réordonner les cours d'un parcours |
| `POST` | `/api/admin/learning/lessons` | Créer une leçon pédagogique |
| `PUT` | `/api/admin/learning/lessons/{id}` | Mettre à jour une leçon |
| `POST` | `/api/admin/learning/quizzes` | Créer le quiz d'un cours |
| `POST` | `/api/admin/learning/questions` | Ajouter une question dans un quiz |

---

## 5. Comptes de Démonstration & Identifiants

Les comptes ci-dessous sont créés uniquement si `SEED_DEMO_DATA=true` (activé dans le profil `dev`). En production, la valeur par défaut est `false` et aucun compte de démonstration n'est ajouté :

| Rôle | Email | Mot de Passe | Usage |
|---|---|---|---|
| **Apprenant (Trader)** | `user@esprit.tn` | `User@123456` | Accès à l'espace étudiant (`dashboard.html`), cours, quiz, simulations, certificats. |
| **Administrateur** | `admin@esprit.tn` | `Admin@123456` | Accès au cockpit de gestion (`admin.html`), statistiques globales, audit de contenu. |

---

## 6. Guide de Démarrage & Outils de Test

### 1. Démarrer le serveur backend
Ouvrez un terminal dans le dossier du projet :
```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:JWT_SECRET = '<clé de 32 octets encodée en Base64>'
$env:CERTIFICATE_SECRET = '<secret aléatoire privé>'
.\mvnw.cmd spring-boot:run
```
Le serveur démarre sur le port **8082** : `http://localhost:8082`.

### 2. Tester via les interfaces web intégrées
* **Interface Étudiant (Vue Apprenant) :**
  👉 Ouvrez dans votre navigateur : **`http://localhost:8082/dashboard.html`**  
  *(Permet de tester l'inscription, la lecture de cours avec PDF A4, les quiz chrono, les exercices de marché, le radar de compétences et la certification).*
* **Interface Administrateur (Cockpit Décisionnel) :**
  👉 Ouvrez dans votre navigateur : **`http://localhost:8082/admin.html`**  
  *(Connexion automatique en `ROLE_ADMIN`, affichage des statistiques en temps réel, diagnostic des questions échouées et inspection de tous les cours et leçons).*

### 3. Tester via Swagger UI (OpenAPI 3)
La documentation interactive de tous les endpoints est accessible sur :  
👉 **`http://localhost:8082/swagger-ui/index.html`**

### 4. Console Base de Données H2 (Profil Dev)
Pour visualiser directement les tables et les clés étrangères :  
👉 **`http://localhost:8082/h2-console`**  
* **JDBC URL :** `jdbc:h2:mem:pi5eme_dev`  
* **Nom d'utilisateur :** `sa`  
* **Mot de passe :** *(laisser vide)*

### 5. Exécution des tests automatisés
Pour relancer la suite complète des 77 tests de validation Maven :
```powershell
.\mvnw.cmd test
```
Les résultats réels des tests doivent être vérifiés à chaque exécution.

## Configuration sécurisée (mise à jour)

Le profil `dev` n'est pas activé automatiquement. Pour utiliser H2 en local, renseignez `JWT_SECRET` (clé de 32 octets encodée en Base64) et `CERTIFICATE_SECRET`, puis lancez `mvnw.cmd spring-boot:run` avec `SPRING_PROFILES_ACTIVE=dev`. Les comptes de démonstration ne sont créés que si `SEED_DEMO_DATA=true` est explicitement défini. La console H2 utilise `jdbc:h2:mem:pi5eme_dev`.

Configurez `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM` et `FRONTEND_RESET_URL` pour envoyer les liens de réinitialisation par courriel. Configurez `CORS_ALLOWED_ORIGINS` avec les origines exactes du frontend.

En production, activez `SPRING_PROFILES_ACTIVE=prod`, fournissez `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` et `CERTIFICATE_SECRET`, puis appliquez [la migration MySQL](docs/migrations/2026-11-learning-security-updates-mysql.sql) avant le démarrage (`ddl-auto=validate`). Le frontend de production utilise `/api`; le reverse proxy doit router ce chemin vers le backend.

### Migrations MySQL Learning

Pour une base qui a déjà reçu la migration de sécurité, appliquez ensuite `docs/migrations/2026-11-learning-practical-attempts-enrollment-mysql.sql` avant le redémarrage. Elle rattache les tentatives existantes à l’inscription la plus récente de chaque apprenant et conserve les XP. Pour les apprenants sans inscription, elle crée une inscription au premier parcours publié ; s’il n’existe aucun parcours publié, l’insertion échoue sans supprimer les tentatives.
