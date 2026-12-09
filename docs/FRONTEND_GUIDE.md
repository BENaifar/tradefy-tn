# 🚀 Guide d'Intégration Frontend (Angular / React / TypeScript) — Module Trading Academy

> **Base URL (Développement) :** `http://localhost:8085` (profil `dev`) ou `http://localhost:8082` (profil par défaut)  
> **Origines CORS Autorisées (`app.cors.allowed-origins`) :** `http://localhost:4200`, `http://localhost:3000`  
> **En-têtes CORS Autorisés :** `Authorization`, `Content-Type`, `Accept`, `Origin`, `X-Requested-With`  
> **Enveloppe Standard :** Toutes les réponses HTTP `200`/`201` utilisent `ApiResponse<T>` (`{ success, message, data, timestamp }`).  
> **Règle d'Or Sécurité :** N'envoyez **jamais** de `userId` dans les requêtes. Le backend extrait l'apprenant directement depuis le token JWT Bearer.

---

## 1. Configuration CORS & Authentification

### A. Préflight `OPTIONS`
Le backend autorise nativement les origines configurées dans `application.properties` :
```properties
app.cors.allowed-origins=http://localhost:4200,http://localhost:3000
```
Un appel `OPTIONS /api/learning/paths` avec `Origin: http://localhost:4200`, `Access-Control-Request-Method: GET` et `Access-Control-Request-Headers: Authorization, Content-Type` retourne `200 OK` avec :
- `Access-Control-Allow-Origin: http://localhost:4200`
- `Access-Control-Allow-Methods: GET,POST,PUT,PATCH,DELETE,OPTIONS`
- `Access-Control-Allow-Headers: Authorization, Content-Type`
- `Access-Control-Allow-Credentials: true`

---

## 2. Formules Mathématiques, XP, Scénarios & Badges (Alignés sur le Code)

### A. Constante Unique de Réussite (`PASSING_SCORE`)
- **Scénarios d'application (`ScenarioScoringEngine.PASSING_SCORE` & `XpCalculator.PASSING_SCORE`) :** `70.00` / 100.
- **Quiz théoriques (`Quiz.passingScore`) :** `75.00` / 100 par défaut.

### B. Formule du Score des Scénarios (`ScenarioScoringEngine`)
$$\text{finalScore} = 0.6 \times \text{rulesPct} + 0.2 \times (100 - \text{avgRisk}) + 0.2 \times \min(100, \max(0, \text{profitPct}))$$
- Validation (`passed = true`) si et seulement si $\text{finalScore} \ge 70.00$ (`PASSING_SCORE`).

### C. Calculateur d'XP Unifié (`XpCalculator`)
- **Leçon validée :** $+50\text{ XP}$ (`LESSON_XP`, attribué une seule fois par leçon).
- **Quiz réussi :** $+150\text{ XP}$ (`QUIZ_PASS_XP`, attribué uniquement à la première réussite ; $0\text{ XP}$ si échec).
- **Scénario réussi ($\text{finalScore} \ge 70.00$, statut `COMPLETED`) :**
  $$\text{XP} = \operatorname{round}\left(\frac{\text{finalScore}}{100} \times \text{BaseXP}\right)$$
  où $\text{BaseXP} = 50$ (`BEGINNER`), $100$ (`INTERMEDIATE`), $200$ (`ADVANCED`). Seule la meilleure session terminée par scénario est comptabilisée ($0\text{ XP}$ si échec ou `ABANDONED`).
- **Bonus de Fin de Parcours :** $+300\text{ XP}$ (`PATH_COMPLETION_BONUS_XP`, une seule fois par parcours entièrement certifié).
- **Bonus Podium Défis Hebdomadaires :** 1er = $+100\text{ XP}$, 2e = $+60\text{ XP}$, 3e = $+30\text{ XP}$ (attribué uniquement lorsque la semaine ISO est terminée).
- **Niveau (`currentLevel`) :**
  $$\text{currentLevel} = 1 + \left\lfloor\frac{\text{totalXP}}{500}\right\rfloor$$

### D. Radar de Maîtrise des Compétences XAI (`SkillMasteryCalculator`)
- Pondération par difficulté : `BEGINNER = 1.0`, `INTERMEDIATE = 1.5`, `ADVANCED = 2.0`, `SCENARIO = 3.0`.
- Facteur d'oubli temporel (récence) : $0.85^i$ ($i = 0$ pour l'observation la plus récente).
- Minimum **3 observations** requises par catégorie (`NOT_ENOUGH_DATA` en dessous de 3 observations, sinon `WEAK` $< 50$, `AVERAGE` $< 75$, `MASTERED` $\ge 75$).

### E. Les 6 Scénarios du Catalogue (`MarketScenarioCatalog`)
| # | Code | Type | Difficulté (`BaseXP`) | Compétence (`SkillCategory`) | Cours rattaché |
|---|---|---|---|---|---|
| 1 | `EXERCISE_BREAKOUT_CONFIRMATION` | `EXERCISE` | `INTERMEDIATE` (100 XP) | `MARKET_BASICS` | Cours 1 (`COURSE_MARKET_BASICS`) |
| 2 | `EXERCISE_RISK_SIZING` | `EXERCISE` | `BEGINNER` (50 XP) | `RISK_MANAGEMENT` | Cours 2 (`COURSE_RISK_MANAGEMENT`) |
| 3 | `SIMULATION_RATE_CUT` | `SIMULATION` | `INTERMEDIATE` (100 XP) | `RISK_MANAGEMENT` | Cours 2 (`COURSE_RISK_MANAGEMENT`) |
| 4 | `SIMULATION_FLASH_CRASH` | `SIMULATION` | `ADVANCED` (200 XP) | `RISK_MANAGEMENT` | Cours 2 (`COURSE_RISK_MANAGEMENT`) |
| 5 | `EXERCISE_ASSET_DIVERSIFICATION` | `EXERCISE` | `INTERMEDIATE` (100 XP) | `PORTFOLIO_MANAGEMENT` | Cours 3 (`COURSE_ASSET_CLASSES`) |
| 6 | `SIMULATION_TREND_FOLLOWING` | `SIMULATION` | `ADVANCED` (200 XP) | `TECHNICAL_ANALYSIS` | Cours 3 (`COURSE_ASSET_CLASSES`) |

### F. Badges et Conditions d'Attribution (`ProgressionServiceImpl`)
| Badge (`BadgeType`) | Condition exacte dans le code |
|---|---|
| `FIRST_COURSE_COMPLETED` | Au moins 1 quiz réussi (`status == PASSED`). |
| `PERFECT_QUIZ` | Au moins 1 quiz obtenu avec un score parfait de `100%`. |
| `DISCIPLINED_TRADER` | Au moins 1 session `COMPLETED` avec `riskScore <= 30` et `profitLoss > 0`. |
| `PORTFOLIO_MASTER` | Au moins 1 session de scénario terminée (`status == COMPLETED`). |
| `PATH_GRADUATE` | Au moins 1 parcours certifié (tous ses cours publiés ont quiz réussi ET scénario validé). |
| `XP_CENTURION` | Total XP $\ge 500$ (Niveau $\ge 2$). |
| `XP_MASTER` | Total XP $\ge 1500$ (Niveau $\ge 4$). |

---

## 3. Répertoire des Endpoints REST & Rôles

| Méthode | Endpoint | Rôle | Description |
|---|---|---|---|
| `GET` | `/api/learning/paths` | `USER` / `ADMIN` | Parcours publiés avec progression des leçons, quiz/scénarios validés et statut `certified`. |
| `GET` | `/api/learning/paths/{id}/certificate` | `USER` / `ADMIN` | Certificat officiel (`CERT-TA-<pathId>-<HASH16>` sans `userId` en clair ; `403` si non terminé). |
| `GET` | `/api/learning/certificates/verify/{code}` | **Public (sans token)** | Vérifie un code de certificat (`valid`, `pathTitle`, `learnerDisplayName`, `averageScore`, `issuedAt`). |
| `POST` | `/api/learning/enrollments` | `USER` / `ADMIN` | Inscription au parcours `{ "pathId": 1 }`. |
| `GET` | `/api/learning/my-enrollments` | `USER` / `ADMIN` | Mes inscriptions avec `lessonsCompletedPercent`, `certified`, `certifiedAt`. |
| `GET` | `/api/learning/courses/{id}` | `USER` / `ADMIN` | Détail d'un cours (`403` si verrouillé, `404` si `DRAFT`). |
| `GET` | `/api/learning/lessons/{id}` | `USER` / `ADMIN` | Contenu d'une leçon (`403` si cours verrouillé). |
| `POST` | `/api/learning/lessons/{id}/complete` | `USER` / `ADMIN` | Marque la leçon comme terminée ($+50\text{ XP}$). |
| `POST` | `/api/learning/quizzes/{id}/start` | `USER` / `ADMIN` | Démarre/reprend un quiz (par défaut : `5` tentatives / 24h, `0` min d'attente). |
| `POST` | `/api/learning/attempts/{id}/submit` | `USER` (Propriétaire) | Soumet les réponses du quiz et renvoie la correction complète. |
| `GET` | `/api/learning/attempts/{id}/result` | `USER` (Propriétaire) | Résultat détaillé d'une tentative terminée. |
| `GET` | `/api/learning/my-quiz-history` | `USER` / `ADMIN` | Historique de mes tentatives de quiz. |
| `GET` | `/api/learning/scenarios` | `USER` / `ADMIN` | Catalogue des 6 scénarios. |
| `GET` | `/api/learning/exercises` | `USER` / `ADMIN` | Catalogue des 3 exercices pratiques (`ScenarioType.EXERCISE`). |
| `POST` | `/api/learning/exercises/{id}/start` | `USER` / `ADMIN` | Démarre un exercice par son code ou numéro (`1`, `2`, `3`). |
| `POST` | `/api/learning/scenarios/{code}/start` | `USER` / `ADMIN` | Démarre une session (`409` si déjà active, `403` si cours verrouillé). |
| `GET` | `/api/learning/sessions/{id}` | `USER` (Propriétaire) | Étape courante de la session active. |
| `POST` | `/api/learning/sessions/{id}/decisions` | `USER` (Propriétaire) | Soumet `{ "choiceId": "..." }` (`400` si champ pirate injecté). |
| `POST` | `/api/learning/sessions/{id}/finish` | `USER` (Propriétaire) | Clôture la session (`409` si étapes incomplètes ; idempotent une fois terminé). |
| `POST` | `/api/learning/sessions/{id}/abandon` | `USER` (Propriétaire) | Abandonne la session (`status = ABANDONED`, `0 XP`, `passed = false`). |
| `GET` | `/api/learning/sessions/{id}/result` | `USER` (Propriétaire) | Bilan final de la session (`409` si non terminée). |
| `GET` | `/api/learning/my-simulation-history` | `USER` / `ADMIN` | Historique paginé des sessions. |
| `GET` | `/api/learning/challenges` | `USER` / `ADMIN` | Défis hebdomadaires de la semaine ISO courante. |
| `GET` | `/api/learning/challenges/{code}/leaderboard` | `USER` / `ADMIN` | Classement paginé (max 50) anonymisé (`Prénom + Initiale`). |
| `GET` | `/api/learning/challenges/me` | `USER` / `ADMIN` | Mes participations, rang et bonus de défis. |
| `GET` | `/api/learning/me/progress` | `USER` / `ADMIN` | Niveau, XP détaillé, badges et radar. |
| `GET` | `/api/learning/me/skills` | `USER` / `ADMIN` | Compétences XAI avec `mastery`, `level`, `trend`, `improvement`. |
| `GET` | `/api/learning/me/recommendations` | `USER` / `ADMIN` | Recommandations adaptatives XAI. |
| `GET` | `/api/admin/learning/stats` | **`ADMIN` uniquement** | Statistiques globales agrégées à la volée (zéro donnée personnelle). |
| `GET` | `/api/admin/learning/stats/paths/{id}` | **`ADMIN` uniquement** | Statistiques détaillées d'un parcours spécifique. |
| `CRUD` | `/api/admin/learning/**` | **`ADMIN` uniquement** | Gestion complète des parcours, cours, leçons, quiz et questions. |

---

## 4. Codes d'Erreur HTTP & Gestion de la Concurrence

| Code HTTP | Cas de figure |
|---|---|
| `400 Bad Request` | Validation `@Valid` échouée, champ JSON inconnu (`@JsonAnySetter`), tentative déjà soumise, ou publication d'un contenu incomplet. |
| `401 Unauthorized` | Token JWT absent, invalide ou expiré. |
| `403 Forbidden` | Cours verrouillé (`CourseAccessPolicy`), certificat non débloqué, ou route `/api/admin/learning/**` appelée par un `ROLE_USER`. |
| `404 Not Found` | Ressource inexistante, contenu `DRAFT`/`ARCHIVED` côté apprenant, ou tentative/session appartenant à un autre utilisateur. |
| `409 Conflict` | Session déjà active, clôture `/finish` avant la dernière étape, dépassement du quota de tentatives de quiz (`5/24h`), suppression d'un contenu utilisé, ou conflit de concurrence (`OptimisticLockingFailureException` / `@Version`). |

---

## 5. Limites Connues & Choix d'Architecture

1. **PnL Pédagogique Simulé (`PriceEngine`) :**
   Le PnL (`profitLoss`, `resultPnl`) des scénarios d'apprentissage est calculé de manière déterministe à partir des choix pédagogiques (`choiceId`) et des cours générés par `PriceEngine` (`StrictMath` + `seed`). Il ne s'agit pas d'un carnet d'ordres boursier réel ni d'un portefeuille financier réel.
2. **Calculs à la Volée (Strictement 8 Entités JPA) :**
   Conformément à la contrainte architecturale de **8 entités relationnelles** (`LearningPath`, `Course`, `Lesson`, `Quiz`, `Question`, `Enrollment`, `QuizAttempt`, `ScenarioSession`) et **3 clés étrangères vers `users`**, les certificats, les classements hebdomadaires ISO, les badges, le radar XAI et les statistiques d'administration (`/api/admin/learning/stats`) sont calculés à la volée via des requêtes d'agrégation (`COUNT`, `AVG`, `GROUP BY`) sans aucune table supplémentaire.

---

## 6. Exemples JSON Réels

### A. Vérification Publique d'un Certificat (`GET /api/learning/certificates/verify/{code}`)
**Code authentique (`GET /api/learning/certificates/verify/CERT-TA-13-5CC4620355F35E6C`) — HTTP 200 OK :**
```json
{
  "success": true,
  "message": "Certificat authentique et verifie",
  "data": {
    "valid": true,
    "pathTitle": "Parcours Professionnel Marche",
    "learnerDisplayName": "Alice T.",
    "averageScore": 88.75,
    "issuedAt": "2026-11-07T21:10:31.3288458"
  },
  "timestamp": "2026-11-07T22:10:31.3920138"
}
```

**Code falsifié ou inventé — HTTP 200 OK (`valid = false`, jamais 500) :**
```json
{
  "success": true,
  "message": "Certificat invalide ou introuvable",
  "data": {
    "valid": false,
    "pathTitle": null,
    "learnerDisplayName": null,
    "averageScore": null,
    "issuedAt": null
  },
  "timestamp": "2026-11-07T22:10:31.4242983"
}
```

### B. Statistiques Globales Admin (`GET /api/admin/learning/stats`)
**Réponse réelle HTTP 200 (`ROLE_ADMIN` uniquement — aucune donnée personnelle) :**
```json
{
  "success": true,
  "message": "Statistiques globales recuperees avec succes",
  "data": {
    "learners": {
      "totalEnrolled": 1,
      "activeLast7Days": 1,
      "newLast7Days": 1
    },
    "paths": [
      {
        "pathId": 1,
        "title": "Trading Academy : Fondations de Salle de Marche",
        "enrolled": 1,
        "completionRate": 0.00,
        "certifiedCount": 0
      },
      {
        "pathId": 2,
        "title": "Trading Academy : Strategies Quantitatives, Macro et Psychologie",
        "enrolled": 0,
        "completionRate": 0.00,
        "certifiedCount": 0
      }
    ],
    "courses": [
      {
        "courseId": 1,
        "title": "Microstructure des Marches et Carnet d'Ordres",
        "averageLessonProgress": 100.00,
        "quizPassRate": 50.00
      },
      {
        "courseId": 2,
        "title": "Gestion du Risque et Money Management",
        "averageLessonProgress": 100.00,
        "quizPassRate": 100.00
      },
      {
        "courseId": 3,
        "title": "Les classes d'actifs",
        "averageLessonProgress": 50.00,
        "quizPassRate": 0.00
      },
      {
        "courseId": 4,
        "title": "Analyse Technique et Structure de Tendance",
        "averageLessonProgress": 0.00,
        "quizPassRate": 0.00
      },
      {
        "courseId": 5,
        "title": "Analyse Fondamentale et Politiques Monetaires",
        "averageLessonProgress": 0.00,
        "quizPassRate": 0.00
      },
      {
        "courseId": 6,
        "title": "Psychologie du Trader et Biais Cognitifs",
        "averageLessonProgress": 0.00,
        "quizPassRate": 0.00
      }
    ],
    "quizzes": {
      "byQuiz": [
        {
          "quizId": 1,
          "title": "Evaluation : Microstructure et Carnet d'Ordres",
          "attempts": 2,
          "passRate": 50.00,
          "averageScore": 75.00,
          "averageAttemptsPerUser": 2.00
        },
        {
          "quizId": 2,
          "title": "Evaluation : Gestion du Risque Avancee",
          "attempts": 1,
          "passRate": 100.00,
          "averageScore": 83.33,
          "averageAttemptsPerUser": 1.00
        },
        {
          "quizId": 3,
          "title": "Evaluation : Les classes d'actifs et Diversification",
          "attempts": 1,
          "passRate": 0.00,
          "averageScore": 66.67,
          "averageAttemptsPerUser": 1.00
        },
        {
          "quizId": 4,
          "title": "Evaluation : Analyse Technique et Suivi de Tendance",
          "attempts": 0,
          "passRate": 0.00,
          "averageScore": 0.00,
          "averageAttemptsPerUser": 0.00
        },
        {
          "quizId": 5,
          "title": "Evaluation : Analyse Fondamentale et Macroeconomie",
          "attempts": 0,
          "passRate": 0.00,
          "averageScore": 0.00,
          "averageAttemptsPerUser": 0.00
        },
        {
          "quizId": 6,
          "title": "Evaluation : Psychologie et Discipline Emotionnelle",
          "attempts": 0,
          "passRate": 0.00,
          "averageScore": 0.00,
          "averageAttemptsPerUser": 0.00
        }
      ],
      "mostMissedQuestions": [
        {
          "questionId": 12,
          "texte": "Quelle est la reaction disciplinaire imperative a adopter lors d'une serie de 4 pertes consecutives ?",
          "text": "Quelle est la reaction disciplinaire imperative a adopter lors d'une serie de 4 pertes consecutives ?",
          "missRate": 100.00,
          "skillCategory": "RISK_MANAGEMENT"
        },
        {
          "questionId": 17,
          "texte": "Selon la theorie moderne du portefeuille, comment la diversification entre classes d'actifs reduit-elle le risque global ?",
          "text": "Selon la theorie moderne du portefeuille, comment la diversification entre classes d'actifs reduit-elle le risque global ?",
          "missRate": 100.00,
          "skillCategory": "PORTFOLIO_MANAGEMENT"
        },
        {
          "questionId": 18,
          "texte": "Lors d'un choc d'inflation energetique accompagne d'une hausse des taux, quelle classe d'actifs tend a surperformer les obligations a longue duration ?",
          "text": "Lors d'un choc d'inflation energetique accompagne d'une hausse des taux, quelle classe d'actifs tend a surperformer les obligations a longue duration ?",
          "missRate": 100.00,
          "skillCategory": "PORTFOLIO_MANAGEMENT"
        },
        {
          "questionId": 4,
          "texte": "Dans un marche d'actions ou de devises, que designe la 'profondeur de marche' (Market Depth) ?",
          "text": "Dans un marche d'actions ou de devises, que designe la 'profondeur de marche' (Market Depth) ?",
          "missRate": 50.00,
          "skillCategory": "MARKET_BASICS"
        },
        {
          "questionId": 5,
          "texte": "Qu'est-ce qu'une manipulation de carnet de type 'Spoofing' ?",
          "text": "Qu'est-ce qu'une manipulation de carnet de type 'Spoofing' ?",
          "missRate": 50.00,
          "skillCategory": "MARKET_BASICS"
        }
      ]
    },
    "scenarios": {
      "totalCompleted": 3,
      "totalAbandoned": 1,
      "byScenario": [
        {
          "code": "EXERCISE_BREAKOUT_CONFIRMATION",
          "completed": 1,
          "abandoned": 1,
          "passRate": 100.00,
          "averageScore": 85.00
        },
        {
          "code": "EXERCISE_RISK_SIZING",
          "completed": 1,
          "abandoned": 0,
          "passRate": 100.00,
          "averageScore": 88.50
        },
        {
          "code": "SIMULATION_RATE_CUT",
          "completed": 1,
          "abandoned": 0,
          "passRate": 0.00,
          "averageScore": 55.00
        },
        {
          "code": "SIMULATION_FLASH_CRASH",
          "completed": 0,
          "abandoned": 0,
          "passRate": 0.00,
          "averageScore": 0.00
        },
        {
          "code": "EXERCISE_ASSET_DIVERSIFICATION",
          "completed": 0,
          "abandoned": 0,
          "passRate": 0.00,
          "averageScore": 0.00
        },
        {
          "code": "SIMULATION_TREND_FOLLOWING",
          "completed": 0,
          "abandoned": 0,
          "passRate": 0.00,
          "averageScore": 0.00
        }
      ]
    },
    "xp": {
      "averageXpPerLearner": 779.00,
      "levelDistribution": {
        "2": 1
      }
    }
  },
  "timestamp": "2026-11-07T22:10:25.3495867"
}
```

### C. Statistiques Détaillées d'un Parcours (`GET /api/admin/learning/stats/paths/1`)
```json
{
  "success": true,
  "message": "Statistiques du parcours recuperees avec succes",
  "data": {
    "pathId": 1,
    "title": "Trading Academy : Fondations de Salle de Marche",
    "enrolled": 1,
    "completionRate": 0.00,
    "certifiedCount": 0,
    "courses": [
      {
        "courseId": 1,
        "title": "Microstructure des Marches et Carnet d'Ordres",
        "averageLessonProgress": 100.00,
        "quizPassRate": 50.00
      },
      {
        "courseId": 2,
        "title": "Gestion du Risque et Money Management",
        "averageLessonProgress": 100.00,
        "quizPassRate": 100.00
      },
      {
        "courseId": 3,
        "title": "Les classes d'actifs",
        "averageLessonProgress": 50.00,
        "quizPassRate": 0.00
      }
    ],
    "quizzes": [
      {
        "quizId": 1,
        "title": "Evaluation : Microstructure et Carnet d'Ordres",
        "attempts": 2,
        "passRate": 50.00,
        "averageScore": 75.00,
        "averageAttemptsPerUser": 2.00
      },
      {
        "quizId": 2,
        "title": "Evaluation : Gestion du Risque Avancee",
        "attempts": 1,
        "passRate": 100.00,
        "averageScore": 83.33,
        "averageAttemptsPerUser": 1.00
      },
      {
        "quizId": 3,
        "title": "Evaluation : Les classes d'actifs et Diversification",
        "attempts": 1,
        "passRate": 0.00,
        "averageScore": 66.67,
        "averageAttemptsPerUser": 1.00
      }
    ],
    "scenarios": [
      {
        "code": "EXERCISE_BREAKOUT_CONFIRMATION",
        "completed": 1,
        "abandoned": 1,
        "passRate": 100.00,
        "averageScore": 85.00
      },
      {
        "code": "EXERCISE_RISK_SIZING",
        "completed": 1,
        "abandoned": 0,
        "passRate": 100.00,
        "averageScore": 88.50
      },
      {
        "code": "EXERCISE_ASSET_DIVERSIFICATION",
        "completed": 0,
        "abandoned": 0,
        "passRate": 0.00,
        "averageScore": 0.00
      }
    ]
  },
  "timestamp": "2026-11-07T22:10:25.4815872"
}
```

