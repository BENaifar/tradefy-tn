package tn.esprit.pi5eme.learning.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.entity.*;
import tn.esprit.pi5eme.learning.enums.*;
import tn.esprit.pi5eme.learning.repository.*;
import tn.esprit.pi5eme.repository.UserRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@Order(2)
@RequiredArgsConstructor
@Slf4j
public class LearningDataInitializer implements CommandLineRunner {

        @Value("${app.seed-demo-data:false}")
        private boolean seedDemoData;

        private final LearningPathRepository learningPathRepository;
        private final CourseRepository courseRepository;
        private final LessonRepository lessonRepository;
        private final QuizRepository quizRepository;
        private final QuestionRepository questionRepository;
        private final EnrollmentRepository enrollmentRepository;
        private final QuizAttemptRepository quizAttemptRepository;
        private final ScenarioSessionRepository scenarioSessionRepository;
        private final UserRepository userRepository;

        @Override
        public void run(String... args) {
                // Keep demo learner/session fixtures opt-in, while allowing the learning
                // catalogue to receive idempotent course additions on existing databases.
                if (learningPathRepository.count() == 0 && !seedDemoData) {
                        log.info("Catalogue Learning vide : les donnees de demonstration restent desactivees.");
                        return;
                }
                if (learningPathRepository.count() == 0) {
                        log.info("Initialisation du catalogue de formation de la Trading Academy...");

                        // 1. Parcours Fondamental
                        LearningPath path1 = learningPathRepository.save(LearningPath.builder()
                                        .title("Trading Academy : Fondations de Salle de Marche")
                                        .description("Parcours professionnel certifiant pour maitriser la microstructure des marches et la gestion du risque.")
                                        .level(DifficultyLevel.BEGINNER)
                                        .status(PublishStatus.PUBLISHED)
                                        .build());

                        // 2. Cours 1 : Microstructure (Position 1, debloque d'office)
                        Course course1 = courseRepository.save(Course.builder()
                                        .code("COURSE_MARKET_BASICS")
                                        .title("Microstructure des Marches et Carnet d'Ordres")
                                        .description("Fonctionnement du carnet d'ordres, dynamique des prix, spread et slippage.")
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .duration(45)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(1)
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Mecanismes du Carnet d'Ordres et Liquidite")
                                        .content("Le carnet d'ordres centralise en continu les intentions d'achat (Bid) et de vente (Ask). Le meilleur Bid represente le prix le plus eleve qu'un acheteur est pret a payer.")
                                        .resourceUrl("https://academy.esprit.tn/resources/order_book_guide.pdf")
                                        .position(1)
                                        .course(course1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Ordres a Cours Limite vs Ordres au Marche")
                                        .content("Un ordre au marche execute immediatement au meilleur prix disponible mais consomme de la liquidite. Un ordre a cours limite apporte de la liquidite au carnet.")
                                        .resourceUrl("https://academy.esprit.tn/resources/orders_cheatsheet.pdf")
                                        .position(2)
                                        .course(course1)
                                        .build());

                        Quiz quiz1 = quizRepository.save(Quiz.builder()
                                        .title("Evaluation : Microstructure et Carnet d'Ordres")
                                        .duration(15)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course1)
                                        .build());

                        // 6 questions pour MARKET_BASICS (Difficultes variees)
                        questionRepository.save(Question.builder()
                                        .content("Que represente le Spread dans un carnet d'ordres ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("Le spread est la difference exacte entre le cours le plus bas auquel un vendeur accepte de vendre (Ask) et le cours le plus haut qu'un acheteur offre (Bid).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("La moyenne des volumes echanges")
                                        .optionB("L'ecart entre le meilleur prix vendeur (Ask) et le meilleur prix acheteur (Bid)")
                                        .optionC("Le montant des commissions de courtage")
                                        .optionD("La volatilite quotidienne de l'actif")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Quel ordre apporte de la liquidite au carnet de cotation ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("Un ordre limite se place dans le carnet d'ordres en attente d'une contrepartie : il fournit donc de la liquidite (Maker).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("L'ordre au marche (Market Order)")
                                        .optionB("L'ordre Stop Loss declenche")
                                        .optionC("L'ordre a cours limite (Limit Order)")
                                        .optionD("L'ordre d'annulation")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Quel est l'impact d'un ordre au marche (Market Order) agressif de grande taille ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Un ordre agressif de grande taille consomme la liquidite disponible sur plusieurs niveaux de prix, provoquant un glissement de cours (slippage).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("Il ameliore le spread")
                                        .optionB("Il provoque un slippage en consommant plusieurs niveaux du carnet")
                                        .optionC("Il est execute obligatoirement au cours de cloture de la veille")
                                        .optionD("Il annule les ordres limites en attente")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Dans un marche d'actions ou de devises, que designe la 'profondeur de marche' (Market Depth) ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("La profondeur mesure le volume total d'ordres limites presents a differents niveaux de prix au-dessus du Ask et en-dessous du Bid.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("Le nombre total d'instruments cotes")
                                        .optionB("La quantite de titres disponibles a l'achat et a la vente a differents niveaux de prix")
                                        .optionC("L'amplitude de variation maximale autorisee en une seance")
                                        .optionD("Le pourcentage de positions a effet de levier")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Qu'est-ce qu'une manipulation de carnet de type 'Spoofing' ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Le spoofing consiste a placer de faux ordres de grande taille sans intention de les executer, dans le but d'induire en erreur les autres acteurs sur la pression acheteuse ou vendeuse.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("Placer de faux ordres volumineux sans intention d'execution pour fausser la perception de la liquidite")
                                        .optionB("Acheter et vendre simultanement le meme actif sur deux plateformes pour arbitrer")
                                        .optionC("Cloturer automatiquement une position a perte")
                                        .optionD("Calculer le prix moyen pondere par le volume (VWAP)")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Quel phenomene observe-t-on lors d'une 'chasse a la liquidite' (Stop Hunt) sous un support cle ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Le cours casse brievement le support pour declencher les Stop-Loss vendeurs des traders particuliers, permettant aux operateurs institutionnels d'absorber la liquidite a prix avantageux.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("Une cloture definitive de la cotation de l'actif")
                                        .optionB("Une meche basse qui declenche les ordres Stop-Loss avant une vive reintegration du support")
                                        .optionC("Une baisse automatique des taux directeurs")
                                        .optionD("Une annulation des ordres d'achat par la chambre de compensation")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        // 3. Cours 2 : Gestion du Risque (Position 2, necessite quiz 1 valide)
                        Course course2 = courseRepository.save(Course.builder()
                                        .code("COURSE_RISK_MANAGEMENT")
                                        .title("Gestion du Risque et Money Management")
                                        .description("Maitrise du dimensionnement de position (Position Sizing), des Stop-Loss et du ratio Risk/Reward.")
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .duration(60)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(2)
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("La Regle d'Or des 1% de Risque par Trade")
                                        .content("Ne risquez jamais plus de 1% a 2% de votre capital total sur une seule transaction, quelle que soit votre conviction.")
                                        .resourceUrl("https://academy.esprit.tn/resources/risk_sizing_calculator.xlsx")
                                        .position(1)
                                        .course(course2)
                                        .build());

                        Quiz quiz2 = quizRepository.save(Quiz.builder()
                                        .title("Evaluation : Gestion du Risque Avancee")
                                        .duration(20)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course2)
                                        .build());

                        // 6 questions pour RISK_MANAGEMENT (Difficultes variees)
                        questionRepository.save(Question.builder()
                                        .content("Sur un compte de 100 000 EUR avec une regle stricte de 1% de risque par trade, quelle est votre perte maximale admissible ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("1% de 100 000 EUR equivaut a 1 000 EUR de perte maximale acceptee sur le trade en cas de toucher du Stop-Loss.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("500 EUR")
                                        .optionB("1 000 EUR")
                                        .optionC("2 500 EUR")
                                        .optionD("10 000 EUR")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Si votre capital est de 50 000 EUR, que vous visez un gain de 1 500 EUR avec un risque de 500 EUR, quel est votre ratio Risk/Reward ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("Le ratio Risk/Reward compare le gain espere (1500 EUR) au risque encouru (500 EUR), soit un ratio favorable de 1:3.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("1:1")
                                        .optionB("1:2")
                                        .optionC("1:3 (Gain potentiel 3 fois superieur au risque)")
                                        .optionD("3:1 (Perte potentielle 3 fois superieure au gain)")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Que mesure le 'Drawdown maximal' (Maximum Drawdown) d'un compte de trading ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Le Drawdown maximal mesure la plus forte baisse en pourcentage depuis un pic historique de capital jusqu'au creux suivant, avant rebond.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("La perte maximale historique entre le sommet le plus haut et le creux le plus bas")
                                        .optionB("Le rendement mensuel moyen du portefeuille")
                                        .optionC("Le volume de commissions annuel reverse au broker")
                                        .optionD("Le nombre de trades consecutifs gagnants")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Pourquoi l'effet de levier excessif est-il considere comme un accelerateur de ruine ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Un fort levier reduit la marge disponible requise : une variation minime adverse declenche un appel de marge et la liquidation automatique.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("Parce qu'il augmente artificiellement les taux directeurs de la banque centrale")
                                        .optionB("Parce qu'une faible variation defavorable suffit a liquider l'ensemble de la marge du compte")
                                        .optionC("Parce qu'il interdit le placement d'ordres Stop-Loss protecteurs")
                                        .optionD("Parce qu'il ralentit la vitesse d'execution des ordres limites")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Comment calculer la taille optimale de position en actions pour un risque de 500 EUR avec entree a 50 EUR et Stop-Loss a 48 EUR ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Risque par action = 50 - 48 = 2 EUR. Nombre d'actions = Risque total / Risque par action = 500 / 2 = 250 actions.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("100 actions")
                                        .optionB("250 actions (500 EUR de risque / 2 EUR de risque par action)")
                                        .optionC("500 actions")
                                        .optionD("1 000 actions")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Quelle est la reaction disciplinaire imperative a adopter lors d'une serie de 4 pertes consecutives ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("En cas de serie noire, la discipline de gestion exige de reduire la taille des positions par trade (voire faire une pause) pour eviter le trading de revanche.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("Doubler la taille de la position suivante pour se refaire rapidement (Martingale)")
                                        .optionB("Reduire la taille de position de moitie et analyser rigoureusement le respect du plan de trading")
                                        .optionC("Supprimer le Stop-Loss pour donner plus d'air au marche")
                                        .optionD("Changer de strategie et passer en levier maximal sur un actif tres volatil")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        // 4. Cours 3 : Les classes d'actifs (Position 3, necessite Cours 2 valide)
                        Course course3 = courseRepository.save(Course.builder()
                                        .code("COURSE_ASSET_CLASSES")
                                        .title("Les classes d'actifs")
                                        .description("Maitrise des quatre grandes classes d'actifs financiers (actions, obligations, matieres premieres, devises), correlations et diversification de portefeuille.")
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .duration(60)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(3)
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Les Actions (Equities) : Propriete, Dividendes et Valorisation")
                                        .content("Les actions representent une part de propriete dans le capital d'une societe. Leur performance combine le versement de dividendes et l'appreciation du cours, en contrepartie d'un risque de volatilite lie aux resultats de l'entreprise et au cycle economique.")
                                        .resourceUrl("https://academy.esprit.tn/resources/equities_guide.pdf")
                                        .position(1)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Les Obligations (Fixed Income) : Taux d'Interet, Coupon et Duration")
                                        .content("Les obligations sont des titres de creance emis par des Etats ou des entreprises. Leur valeur sur le marche secondaire evolue en sens inverse des taux d'interet selon leur duration, tout en exposant le porteur au risque de credit de l'emetteur.")
                                        .resourceUrl("https://academy.esprit.tn/resources/fixed_income_duration.pdf")
                                        .position(2)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Les Matieres Premieres (Commodities) : Or, Energie et Couverture contre l'Inflation")
                                        .content("Les matieres premieres regroupent les metaux precieux (Or, Argent), l'energie (Petrole Brent/WTI, Gaz) et les produits agricoles. Elles constituent un rempart historique contre les chocs d'inflation et les tensions geopolitiques.")
                                        .resourceUrl("https://academy.esprit.tn/resources/commodities_inflation.pdf")
                                        .position(3)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Les Devises (Forex) : Parites de Change, Differentiels de Taux et Banques Centrales")
                                        .content("Le marche des changes (Forex) cote les devises par paires (ex: EUR/USD, USD/JPY). Les mouvements sont gouvernes par les differentiels de taux directeurs des banques centrales, l'inflation relative et les flux de valeurs refuges.")
                                        .resourceUrl("https://academy.esprit.tn/resources/forex_macro_drivers.pdf")
                                        .position(4)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Les Crypto-Actifs (Digital Assets) : Blockchain, Bitcoin et Gestion du Risque Asymetrique")
                                        .content("Les crypto-actifs constituent une classe d'actifs emergente decentralisee, caracterisee par une cotation continue 24/7 et une forte volatilite. Utilise comme reserve de valeur alternative (l'or numerique pour Bitcoin) ou comme carburant d'ecosystemes applicatifs (Ethereum), l'investissement en actifs numeriques requiert un dimensionnement strict (1 a 5% d'allocation maximale) et une comprehension des risques technologiques et de liquidite.")
                                        .resourceUrl("https://academy.esprit.tn/resources/crypto_risk_management.pdf")
                                        .position(5)
                                        .course(course3)
                                        .build());

                        Quiz quiz3 = quizRepository.save(Quiz.builder()
                                        .title("Evaluation : Les classes d'actifs et Diversification")
                                        .duration(20)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course3)
                                        .build());

                        // 6 questions avec explications pour le cours "Les classes d'actifs"
                        questionRepository.save(Question.builder()
                                        .content("Quelle est la difference fondamentale entre une action et une obligation ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("L'action confere un droit de propriete sur le capital et des dividendes variables, tandis que l'obligation est un titre de creance donnant droit au remboursement du nominal et a un coupon contractuel.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("L'action garantit le capital investi alors que l'obligation ne verse aucun interet")
                                        .optionB("L'action est un titre de propriete a revenu variable tandis que l'obligation est un titre de creance")
                                        .optionC("L'obligation est cotee uniquement sur le marche des devises")
                                        .optionD("Il n'existe aucune difference juridique ou financiere entre les deux")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Comment evolue le prix d'une obligation a taux fixe existante lorsque les taux d'interet du marche montent fortement ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("Lorsque les nouveaux emprunts offrent des taux plus eleves, les anciennes obligations a coupon plus faible perdent de la valeur : le prix d'une obligation varie en sens inverse des taux d'interet.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("Le prix de l'obligation baisse mecaniquement en raison de la relation inverse prix/taux")
                                        .optionB("Le prix de l'obligation augmente proportionnellement a la hausse des taux")
                                        .optionC("Le prix d'une obligation reste fixe jusqu'a son echeance sur le marche secondaire")
                                        .optionD("Le coupon annuel est automatiquement double par l'emetteur")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Quel role joue traditionnellement l'Or (matiere premiere precieuse) dans une allocation multi-classes d'actifs ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("L'or est un actif reel sans risque de defaut d'emetteur, utilise comme valeur refuge en periode de crise systemique et de perte de pouvoir d'achat des monnaies fiduciaires.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("Fournir un dividende trimestriel garanti par les banques centrales")
                                        .optionB("Augmenter le risque de change sur les actions technologiques")
                                        .optionC("Servir de valeur refuge et de couverture contre l'inflation et les crises geopolitiques")
                                        .optionD("Remplacer les liquidites de court terme sans aucune volatilite")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Sur le marche des devises (Forex), quel facteur macroeconomique favorise l'appreciation d'une devise par rapport a une autre ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Un relevement des taux directeurs par la banque centrale attire les flux de capitaux internationaux a la recherche de rendement (Carry Trade), soutenant la demande pour cette devise.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("Une baisse durable des taux directeurs vers zero")
                                        .optionB("Un differentiel de taux d'interet reel positif soutenu par une politique monetaire restrictive")
                                        .optionC("Une hyperinflation domestique non maitrisee")
                                        .optionD("La fermeture definitive de la balance commerciale")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Selon la theorie moderne du portefeuille, comment la diversification entre classes d'actifs reduit-elle le risque global ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("En combinant des classes d'actifs faiblement ou negativement correlees (ex: actions, obligations souveraines, or), la volatilite globale du portefeuille est inferieure a la moyenne ponderee des volatilites individuelles.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("En combinant des classes d'actifs presentant des correlations faibles ou negatives entre elles")
                                        .optionB("En concentrant 100% du capital sur les actions du meme secteur")
                                        .optionC("En choisissant uniquement des actifs ayant une correlation parfaite egale a +1.0")
                                        .optionD("En supprimant tous les ordres Stop-Loss sur le portefeuille")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Lors d'un choc d'inflation energetique accompagne d'une hausse des taux, quelle classe d'actifs tend a surperformer les obligations a longue duration ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Les obligations longues subissent de plein fouet la remontee des taux, tandis que les matieres premieres (energie, metaux) captent directement la hausse des prix physiques.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("Les obligations a 30 ans a taux fixe nul")
                                        .optionB("Les matieres premieres reelles (energie et metaux precieux)")
                                        .optionC("Les emprunts d'Etat a rendement negatif")
                                        .optionD("Les actions surendettees sans pouvoir de fixation des prix")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        // 5. Second parcours en statut DRAFT (avec 6 questions par skillCategory :
                        // TECHNICAL_ANALYSIS, FUNDAMENTAL_ANALYSIS, TRADING_PSYCHOLOGY)
                        seedSecondDraftPath();

                        // 6. Eleve de demo avec progression avancee, tentatives de quiz et sessions
                        // variees (reussies, ratees, abandonnees)
                        seedAdvancedDemoLearner(path1, course1, course2, course3, quiz1, quiz2, quiz3);

                        log.info("Catalogue Trading Academy initialise avec succes (2 parcours dont 1 DRAFT, 10 cours, 20 lecons, 10 quiz, 52 questions, 1 apprenant de demo avance).");
                }
                // Also runs on existing databases so course additions appear without recreating the catalogue.
                seedAdditionalPublishedCourses();
                if (seedDemoData) {
                        seedCompletedDemoLearner();
                }
        }

        private void seedAdditionalPublishedCourses() {
                LearningPath path = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED).stream()
                                .filter(candidate -> "Trading Academy : Fondations de Salle de Marche"
                                                .equalsIgnoreCase(candidate.getTitle()))
                                .findFirst()
                                .orElse(null);
                if (path == null) {
                        log.warn("Ajout des cours avance ignore : parcours publie des fondations introuvable.");
                        return;
                }

                List<SeedCourse> additions = List.of(
                                new SeedCourse("COURSE_TREND_STRUCTURE", "Tendance et structure du marche",
                                                "Lire les sommets et creux, distinguer tendance et range, puis construire une hypothese de marche.",
                                                DifficultyLevel.BEGINNER, 45, SkillCategory.TECHNICAL_ANALYSIS,
                                                "Identifier une tendance", "Une tendance haussiere se caracterise par des sommets et des creux globalement ascendants. Une tendance baissiere presente des sommets et des creux descendants. Une succession de mouvements sans direction nette correspond plutot a un range.",
                                                "Supports, resistances et invalidation", "Un support et une resistance sont des zones de reaction potentielles, pas des niveaux garantis. Une cassure doit etre observee avec son contexte et peut etre invalidee par une reintegration rapide de la zone.",
                                                List.of(
                                                                q("Dans une tendance haussiere reguliere, que font generalement les creux successifs ?", "Des creux ascendants indiquent que les acheteurs interviennent progressivement plus haut.", "Ils montent", "Ils descendent", "Ils restent toujours identiques", "Ils disparaissent", AnswerChoice.A),
                                                                q("Un prix oscille entre deux bornes sans progression durable. Quel regime de marche decrit le mieux cette situation ?", "Une oscillation horizontale entre deux zones correspond a un range.", "Une tendance haussiere", "Un range", "Une tendance baissiere", "Une absence de cotation", AnswerChoice.B),
                                                                q("Comment faut-il traiter un support sur un graphique ?", "Un support est une zone d'interet, pas une garantie que le prix rebondira.", "Comme une garantie de rebond", "Comme une zone d'interet a confirmer", "Comme un ordre d'achat automatique", "Comme une resistance superieure", AnswerChoice.B),
                                                                q("Quel element invalide le plus clairement une hypothese de cassure haussiere ?", "Une reintegration rapide sous la zone de cassure contredit l'hypothese de continuation.", "Une acceleration au-dessus de la zone", "Une reintegration rapide sous la zone", "Un volume confirme", "Un nouveau sommet", AnswerChoice.B))),
                                new SeedCourse("COURSE_CANDLESTICK_PRICE_ACTION", "Bougies japonaises et confirmation de signal",
                                                "Interpreter le corps et les meches des bougies sans confondre une figure visuelle avec une certitude.",
                                                DifficultyLevel.BEGINNER, 45, SkillCategory.TECHNICAL_ANALYSIS,
                                                "Lire le langage des bougies", "Le corps d'une bougie represente l'ecart entre ouverture et cloture. Les meches montrent les extremes atteints pendant la periode. Une bougie doit toujours etre lue dans son contexte.",
                                                "Confirmation et faux signaux", "Une figure de retournement ne suffit pas a elle seule pour entrer en position. Le niveau, la cloture, le volume et le risque de faux signal doivent etre examines avant toute decision.",
                                                List.of(
                                                                q("Que represente le corps d'une bougie japonaise ?", "Le corps relie le prix d'ouverture au prix de cloture de la periode.", "Le plus haut et le plus bas", "L'ouverture et la cloture", "Le volume total", "Le spread uniquement", AnswerChoice.B),
                                                                q("Que montrent principalement les meches d'une bougie ?", "Les meches indiquent les prix extremes atteints pendant la periode.", "Les prix extremes atteints", "Le prix de cloture du mois", "Le nombre d'ordres limites", "Le rendement garanti", AnswerChoice.A),
                                                                q("Une bougie de retournement apparait seule, loin d'un niveau important. Quelle attitude est la plus prudente ?", "Une figure seule ne suffit pas ; le contexte et la confirmation comptent.", "Entrer avec tout le capital", "Attendre une confirmation et evaluer le risque", "Ignorer le stop-loss", "Augmenter l'effet de levier", AnswerChoice.B),
                                                                q("Pourquoi une cassure intraperiodique peut-elle etre un faux signal ?", "Le prix peut depasser un niveau puis cloturer de nouveau a l'interieur de la zone.", "Parce qu'une bougie n'a jamais de cloture", "Parce que le prix peut reintegrer la zone avant la cloture", "Parce que le volume n'existe pas", "Parce qu'un support ne peut pas casser", AnswerChoice.B))),
                                new SeedCourse("COURSE_PORTFOLIO_CONSTRUCTION", "Construire un portefeuille diversifie",
                                                "Relier allocation, diversification, correlations et reequilibrage a un objectif de risque.",
                                                DifficultyLevel.INTERMEDIATE, 50, SkillCategory.PORTFOLIO_MANAGEMENT,
                                                "Allocation et diversification", "L'allocation repartit le capital entre categories d'actifs selon un objectif et une tolerance au risque. Diversifier plusieurs actifs fortement correles peut reduire moins le risque qu'on ne le pense.",
                                                "Correlation et reequilibrage", "La correlation mesure la tendance de deux actifs a evoluer ensemble. Le reequilibrage ramene periodiquement le portefeuille vers ses poids cibles et doit tenir compte des couts et de l'horizon.",
                                                List.of(
                                                                q("Quel est l'objectif principal de la diversification entre actifs peu correles ?", "Les actifs peu correles peuvent reduire les fluctuations globales du portefeuille.", "Garantir un profit", "Reduire la concentration et le risque global", "Supprimer tout risque de marche", "Multiplier les transactions", AnswerChoice.B),
                                                                q("Deux actifs ont une correlation proche de +1. Que peut-on en deduire ?", "Ils ont tendance a evoluer dans le meme sens, donc leur combinaison diversifie moins.", "Ils evoluent souvent dans le meme sens", "Ils evoluent toujours en sens oppose", "L'un est sans risque", "Leur rendement est garanti", AnswerChoice.A),
                                                                q("A quoi sert le reequilibrage d'un portefeuille ?", "Il ramene les poids des positions vers les objectifs d'allocation definis.", "A poursuivre chaque actif qui monte", "A restaurer les poids cibles du portefeuille", "A garantir que toutes les positions gagnent", "A remplacer le plan de risque", AnswerChoice.B),
                                                                q("Que faut-il definir avant de choisir une allocation ?", "Les objectifs, l'horizon et la tolerance au risque encadrent l'allocation.", "Le dernier actif a la mode", "L'horizon et la tolerance au risque", "Le rendement maximal garanti", "Le nombre de graphiques ouverts", AnswerChoice.B))),
                                new SeedCourse("COURSE_TRADING_JOURNAL", "Psychologie du trader et journal de decision",
                                                "Reconnaitre les biais, respecter un plan et apprendre de ses decisions avec un journal structure.",
                                                DifficultyLevel.BEGINNER, 40, SkillCategory.TRADING_PSYCHOLOGY,
                                                "Biais et discipline", "Le FOMO pousse a entrer par peur de rater un mouvement. La revanche pousse a augmenter le risque apres une perte. Les reconnaitre aide a interrompre une decision impulsive.",
                                                "Journal et revue de methode", "Un journal utile consigne le contexte, la these, le risque prevu, le signal d'invalidation et le respect du plan. La qualite d'une decision se mesure selon la methode, pas seulement selon son resultat.",
                                                List.of(
                                                                q("Le FOMO pousse principalement le trader a...", "Le FOMO est la peur de manquer un mouvement et conduit souvent a une entree precipitee.", "Attendre un signal conforme", "Entrer par peur de manquer le mouvement", "Reduire son exposition selon le plan", "Tenir un journal", AnswerChoice.B),
                                                                q("Que signifie le trading de revanche ?", "Le trader prend un risque supplementaire pour tenter de recuperer rapidement une perte.", "Respecter une limite de perte", "Augmenter le risque pour recuperer une perte", "Diversifier son portefeuille", "Attendre une confirmation", AnswerChoice.B),
                                                                q("Quelle information rend un journal de trading le plus utile ?", "Noter la these, le risque et le signal d'invalidation permet une revue exploitable.", "Uniquement le profit final", "La these, le risque et l'invalidation prevus", "Le nombre de couleurs du graphique", "Les predictions d'autres traders", AnswerChoice.B),
                                                                q("Une decision conforme au plan se termine par une perte. Comment l'evaluer ?", "Une perte ne rend pas automatiquement mauvaise une decision prise selon une methode coherente.", "Comme une erreur certaine", "Selon le respect du plan et le risque, pas uniquement le PnL", "Comme une raison de doubler la prochaine position", "Comme une preuve que les regles sont inutiles", AnswerChoice.B)))
                );

                int nextPosition = courseRepository.findByPathIdOrderByPositionAsc(path.getId()).stream()
                                .map(Course::getPosition).filter(position -> position != null)
                                .mapToInt(Integer::intValue).max().orElse(0) + 1;
                int added = 0;
                for (SeedCourse seed : additions) {
                        if (courseRepository.findFirstByPathIdAndCode(path.getId(), seed.code()).isPresent()) continue;

                        Course course = courseRepository.save(Course.builder()
                                        .code(seed.code())
                                        .title(seed.title())
                                        .description(seed.description())
                                        .difficulty(seed.difficulty())
                                        .duration(seed.duration())
                                        .status(PublishStatus.PUBLISHED)
                                        .position(nextPosition++)
                                        .skillCategory(seed.skillCategory())
                                        .path(path)
                                        .build());
                        lessonRepository.save(Lesson.builder().title(seed.lessonOneTitle()).content(seed.lessonOneContent())
                                        .position(1).course(course).build());
                        lessonRepository.save(Lesson.builder().title(seed.lessonTwoTitle()).content(seed.lessonTwoContent())
                                        .position(2).course(course).build());
                        Quiz quiz = quizRepository.save(Quiz.builder().title("Evaluation : " + seed.title())
                                        .duration(12).passingScore(new BigDecimal("75.00")).course(course).build());
                        seed.questions().forEach(question -> saveSeedQuestion(quiz, seed.skillCategory(), seed.difficulty(), question));
                        added++;
                }
                log.info("Catalogue Learning : {} cours publies supplementaires ajoutes au parcours {}.", added, path.getTitle());
        }

        private void saveSeedQuestion(Quiz quiz, SkillCategory skill, DifficultyLevel difficulty, SeedQuestion seed) {
                questionRepository.save(Question.builder()
                                .content(seed.content())
                                .type(QuestionType.SINGLE_CHOICE)
                                .difficulty(difficulty)
                                .explanation(seed.explanation())
                                .skillCategory(skill)
                                .optionA(seed.optionA())
                                .optionB(seed.optionB())
                                .optionC(seed.optionC())
                                .optionD(seed.optionD())
                                .correctOption(seed.correctOption())
                                .quiz(quiz)
                                .build());
        }

        private SeedQuestion q(String content, String explanation, String optionA, String optionB,
                        String optionC, String optionD, AnswerChoice correctOption) {
                return new SeedQuestion(content, explanation, optionA, optionB, optionC, optionD, correctOption);
        }

        private record SeedCourse(String code, String title, String description, DifficultyLevel difficulty,
                        int duration, SkillCategory skillCategory, String lessonOneTitle, String lessonOneContent,
                        String lessonTwoTitle, String lessonTwoContent, List<SeedQuestion> questions) {}

        private record SeedQuestion(String content, String explanation, String optionA, String optionB,
                        String optionC, String optionD, AnswerChoice correctOption) {}

        private void seedSecondDraftPath() {
                LearningPath draftPath = learningPathRepository.save(LearningPath.builder()
                                .title("Trading Academy : Strategies Quantitatives, Macro et Psychologie")
                                .description("Parcours avance en preparation couvrant l'analyse technique institutionnelle, la macroeconomie et la finance comportementale.")
                                .level(DifficultyLevel.ADVANCED)
                                .status(PublishStatus.DRAFT)
                                .build());

                // Cours DRAFT 1 : TECHNICAL_ANALYSIS (6 questions)
                Course taCourse = courseRepository.save(Course.builder()
                                .code("COURSE_TECHNICAL_ANALYSIS")
                                .title("Analyse Technique et Structure de Tendance")
                                .description("Identification des structures de marche, moyennes mobiles institutionnelles et divergences de momentum.")
                                .difficulty(DifficultyLevel.ADVANCED)
                                .duration(60)
                                .status(PublishStatus.DRAFT)
                                .position(1)
                                .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Structure de Marche (Higher Highs / Higher Lows) et Moyennes Mobiles")
                                .content("Une tendance haussiere saine se caracterise par des sommets et des creux ascendants soutenus par la moyenne mobile exponentielle 20 periodes.")
                                .position(1)
                                .course(taCourse)
                                .build());

                Quiz taQuiz = quizRepository.save(Quiz.builder()
                                .title("Evaluation : Analyse Technique et Suivi de Tendance")
                                .duration(20)
                                .passingScore(new BigDecimal("75.00"))
                                .course(taCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Question Analyse Technique #" + i
                                                        + " : Quel signal valide la poursuite d'une tendance haussiere institutionnelle ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("Un repli controle sur support dynamique (pullback) avec reprise des volumes acheteurs confirme la structure haussiere.")
                                        .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                                        .optionA("Un achat impulsif sous une resistance majeure sans volume")
                                        .optionB("Un pullback sur support dynamique avec creux ascendant et reprise du volume")
                                        .optionC("Une divergence baissiere prononcee sous resistance")
                                        .optionD("Une cassure baissiere de la moyenne mobile 200 periodes")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(taQuiz)
                                        .build());
                }

                // Cours DRAFT 2 : FUNDAMENTAL_ANALYSIS (6 questions)
                Course faCourse = courseRepository.save(Course.builder()
                                .code("COURSE_FUNDAMENTAL_ANALYSIS")
                                .title("Analyse Fondamentale et Politiques Monetaires")
                                .description("Evaluation macroeconomique, banques centrales, inflation et valorisation des actifs.")
                                .difficulty(DifficultyLevel.INTERMEDIATE)
                                .duration(50)
                                .status(PublishStatus.DRAFT)
                                .position(2)
                                .skillCategory(SkillCategory.FUNDAMENTAL_ANALYSIS)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Banques Centrales, Taux Directeurs et Courbe des Taux")
                                .content("Les decisions des banques centrales (Fed, BCE) gouvernent le cout du capital et le taux d'actualisation des flux futurs.")
                                .position(1)
                                .course(faCourse)
                                .build());

                Quiz faQuiz = quizRepository.save(Quiz.builder()
                                .title("Evaluation : Analyse Fondamentale et Macroeconomie")
                                .duration(20)
                                .passingScore(new BigDecimal("75.00"))
                                .course(faCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Question Analyse Fondamentale #" + i
                                                        + " : Quel est l'effet direct d'une hausse surprise des taux directeurs sur le taux d'actualisation ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("Une hausse des taux directeurs augmente le taux d'actualisation, ce qui reduit la valeur actuelle nette des flux futurs.")
                                        .skillCategory(SkillCategory.FUNDAMENTAL_ANALYSIS)
                                        .optionA("Il augmente le taux d'actualisation et comprime les multiples de valorisation")
                                        .optionB("Il annule la dette publique")
                                        .optionC("Il garantit la hausse immediate des actions de croissance")
                                        .optionD("Il supprime l'inflation instantanement")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(faQuiz)
                                        .build());
                }

                // Cours DRAFT 3 : TRADING_PSYCHOLOGY (6 questions)
                Course psyCourse = courseRepository.save(Course.builder()
                                .code("COURSE_TRADING_PSYCHOLOGY")
                                .title("Psychologie du Trader et Biais Cognitifs")
                                .description("Maitrise emotionnelle, biais d'aversion a la perte, FOMO et trading de revanche.")
                                .difficulty(DifficultyLevel.INTERMEDIATE)
                                .duration(45)
                                .status(PublishStatus.DRAFT)
                                .position(3)
                                .skillCategory(SkillCategory.TRADING_PSYCHOLOGY)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Neutraliser le FOMO et le Trading de Revanche")
                                .content("La tenue d'un journal de trading et le respect d'un plan predefini eliminent les decisions emotionnelles.")
                                .position(1)
                                .course(psyCourse)
                                .build());

                Quiz psyQuiz = quizRepository.save(Quiz.builder()
                                .title("Evaluation : Psychologie et Discipline Emotionnelle")
                                .duration(15)
                                .passingScore(new BigDecimal("75.00"))
                                .course(psyCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Question Psychologie #" + i
                                                        + " : Quel biais pousse un trader a couper ses gains trop tot et a laisser courir ses pertes ?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("L'effet de disposition (aversion a la realisation d'une perte certaine) pousse a conserver les positions perdantes trop longtemps.")
                                        .skillCategory(SkillCategory.TRADING_PSYCHOLOGY)
                                        .optionA("L'efficience informationnelle pure")
                                        .optionB("L'effet de disposition et l'aversion a la perte")
                                        .optionC("La diversification de Markowitz")
                                        .optionD("L'arbitrage statistique")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(psyQuiz)
                                        .build());
                }
        }

        private void seedAdvancedDemoLearner(
                        LearningPath path1,
                        Course course1,
                        Course course2,
                        Course course3,
                        Quiz quiz1,
                        Quiz quiz2,
                        Quiz quiz3) {
                User demoLearner = userRepository.findByEmail("user@esprit.tn").orElse(null);
                if (demoLearner == null) return; // Learning ne crée ni ne configure les utilisateurs.

                LocalDateTime now = LocalDateTime.now();
                List<Lesson> c1Lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course1.getId());
                List<Lesson> c2Lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course2.getId());
                List<Lesson> c3Lessons = lessonRepository.findByCourseIdOrderByPositionAsc(course3.getId());

                Set<Lesson> completedLessons = new HashSet<>();
                completedLessons.addAll(c1Lessons);
                completedLessons.addAll(c2Lessons);
                if (!c3Lessons.isEmpty()) {
                        completedLessons.add(c3Lessons.get(0));
                        if (c3Lessons.size() > 1) {
                                completedLessons.add(c3Lessons.get(1));
                        }
                }

                enrollmentRepository.save(Enrollment.builder()
                                .user(demoLearner)
                                .path(path1)
                                .enrollmentDate(now.minusDays(3))
                                .status(ProgressStatus.IN_PROGRESS)
                                .progress(new BigDecimal("71.43"))
                                .completedLessons(completedLessons)
                                .build());

                List<Question> q1List = questionRepository.findByQuizIdOrderByIdAsc(quiz1.getId());
                List<Question> q2List = questionRepository.findByQuizIdOrderByIdAsc(quiz2.getId());
                List<Question> q3List = questionRepository.findByQuizIdOrderByIdAsc(quiz3.getId());

                // Tentative 1 sur Quiz 1 : FAILED (50.00% - 3 bonnes, 3 fausses)
                quizAttemptRepository.save(QuizAttempt.builder()
                                .user(demoLearner)
                                .quiz(quiz1)
                                .attemptNumber(1)
                                .startedAt(now.minusDays(3))
                                .expiresAt(now.minusDays(3).plusMinutes(15))
                                .completedAt(now.minusDays(3).plusMinutes(8))
                                .score(new BigDecimal("50.00"))
                                .status(QuizAttemptStatus.FAILED)
                                .shuffleSeed(10101L)
                                .answers(buildSampleAnswers(q1List, 3))
                                .build());

                // Tentative 2 sur Quiz 1 : PASSED (100.00% - 6 bonnes)
                quizAttemptRepository.save(QuizAttempt.builder()
                                .user(demoLearner)
                                .quiz(quiz1)
                                .attemptNumber(2)
                                .startedAt(now.minusDays(2))
                                .expiresAt(now.minusDays(2).plusMinutes(15))
                                .completedAt(now.minusDays(2).plusMinutes(7))
                                .score(new BigDecimal("100.00"))
                                .status(QuizAttemptStatus.PASSED)
                                .shuffleSeed(20202L)
                                .answers(buildSampleAnswers(q1List, q1List.size()))
                                .build());

                // Tentative 1 sur Quiz 2 : PASSED (83.33% - 5 bonnes, 1 fausse)
                quizAttemptRepository.save(QuizAttempt.builder()
                                .user(demoLearner)
                                .quiz(quiz2)
                                .attemptNumber(1)
                                .startedAt(now.minusDays(2).plusHours(2))
                                .expiresAt(now.minusDays(2).plusHours(2).plusMinutes(20))
                                .completedAt(now.minusDays(2).plusHours(2).plusMinutes(11))
                                .score(new BigDecimal("83.33"))
                                .status(QuizAttemptStatus.PASSED)
                                .shuffleSeed(30303L)
                                .answers(buildSampleAnswers(q2List, 5))
                                .build());

                // Tentative 1 sur Quiz 3 : FAILED (66.67% - 4 bonnes, 2 fausses)
                quizAttemptRepository.save(QuizAttempt.builder()
                                .user(demoLearner)
                                .quiz(quiz3)
                                .attemptNumber(1)
                                .startedAt(now.minusDays(1))
                                .expiresAt(now.minusDays(1).plusMinutes(20))
                                .completedAt(now.minusDays(1).plusMinutes(12))
                                .score(new BigDecimal("66.67"))
                                .status(QuizAttemptStatus.FAILED)
                                .shuffleSeed(40404L)
                                .answers(buildSampleAnswers(q3List, 4))
                                .build());

                // Session 1 : ABANDONED sur EXERCISE_BREAKOUT_CONFIRMATION
                scenarioSessionRepository.save(ScenarioSession.builder()
                                .user(demoLearner)
                                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                                .seed(11111L)
                                .currentStep(2)
                                .initialBalance(new BigDecimal("50000.0000"))
                                .currentBalance(new BigDecimal("49500.0000"))
                                .finalBalance(new BigDecimal("49500.0000"))
                                .profitLoss(new BigDecimal("-500.0000"))
                                .riskScore(new BigDecimal("25.00"))
                                .finalScore(BigDecimal.ZERO)
                                .status(ScenarioSessionStatus.ABANDONED)
                                .startedAt(now.minusDays(3))
                                .completedAt(now.minusDays(3).plusMinutes(5))
                                .feedback("Session abandonnee par l'apprenant. Aucun XP attribue.")
                                .build());

                // Session 2 : COMPLETED & PASSED (85.00) sur EXERCISE_BREAKOUT_CONFIRMATION
                scenarioSessionRepository.save(ScenarioSession.builder()
                                .user(demoLearner)
                                .scenarioCode("EXERCISE_BREAKOUT_CONFIRMATION")
                                .seed(22222L)
                                .currentStep(4)
                                .initialBalance(new BigDecimal("50000.0000"))
                                .currentBalance(new BigDecimal("51250.0000"))
                                .finalBalance(new BigDecimal("51250.0000"))
                                .profitLoss(new BigDecimal("1250.0000"))
                                .riskScore(new BigDecimal("10.00"))
                                .finalScore(new BigDecimal("85.00"))
                                .status(ScenarioSessionStatus.COMPLETED)
                                .startedAt(now.minusDays(2))
                                .completedAt(now.minusDays(2).plusMinutes(9))
                                .feedback("Scenario d'application valide avec succes !")
                                .build());

                // Session 3 : COMPLETED & FAILED (55.00) sur SIMULATION_RATE_CUT
                scenarioSessionRepository.save(ScenarioSession.builder()
                                .user(demoLearner)
                                .scenarioCode("SIMULATION_RATE_CUT")
                                .seed(33333L)
                                .currentStep(4)
                                .initialBalance(new BigDecimal("100000.0000"))
                                .currentBalance(new BigDecimal("96500.0000"))
                                .finalBalance(new BigDecimal("96500.0000"))
                                .profitLoss(new BigDecimal("-3500.0000"))
                                .riskScore(new BigDecimal("45.00"))
                                .finalScore(new BigDecimal("55.00"))
                                .status(ScenarioSessionStatus.COMPLETED)
                                .startedAt(now.minusDays(2).plusHours(3))
                                .completedAt(now.minusDays(2).plusHours(3).plusMinutes(10))
                                .feedback("Scenario non valide (Score < 70%).")
                                .build());

                // Session 4 : COMPLETED & PASSED (88.50) sur EXERCISE_RISK_SIZING (semaine
                // precedente pour ne pas polluer la semaine courante des tests de defis)
                scenarioSessionRepository.save(ScenarioSession.builder()
                                .user(demoLearner)
                                .scenarioCode("EXERCISE_RISK_SIZING")
                                .seed(44444L)
                                .currentStep(4)
                                .initialBalance(new BigDecimal("100000.0000"))
                                .currentBalance(new BigDecimal("102200.0000"))
                                .finalBalance(new BigDecimal("102200.0000"))
                                .profitLoss(new BigDecimal("2200.0000"))
                                .riskScore(new BigDecimal("12.00"))
                                .finalScore(new BigDecimal("88.50"))
                                .status(ScenarioSessionStatus.COMPLETED)
                                .startedAt(now.minusDays(9))
                                .completedAt(now.minusDays(9).plusMinutes(12))
                                .feedback("Scenario d'application valide avec succes !")
                                .build());

                seedCurrentWeekChallengeDemoParticipants(now);
        }

        private void seedCurrentWeekChallengeDemoParticipants(LocalDateTime now) {
                String[][] demoUsers = {
                                {"Karim", "Ben Ali", "karim.benali.demo@esprit.tn", "94.00", "15.00", "3200.0000"},
                                {"Sarah", "Drissi", "sarah.drissi.demo@esprit.tn", "88.50", "18.00", "2150.0000"},
                                {"Mehdi", "Gharbi", "mehdi.gharbi.demo@esprit.tn", "82.00", "22.00", "1400.0000"},
                                {"Leila", "Trabelsi", "leila.trabelsi.demo@esprit.tn", "76.50", "26.00", "850.0000"},
                                {"Amine", "Kefi", "amine.kefi.demo@esprit.tn", "71.00", "30.00", "420.0000"},
                                {"Yassine", "Mami", "yassine.mami.demo@esprit.tn", "64.00", "38.00", "-650.0000"}
                };

                for (int i = 0; i < demoUsers.length; i++) {
                        String[] d = demoUsers[i];
                        final String email = d[2];
                        User u = userRepository.findByEmail(email).orElse(null);
                        if (u == null) continue; // Ne pas créer d'utilisateurs depuis Learning.

                        LocalDateTime sTime = now.minusHours(4 + i * 2);
                        LocalDateTime cTime = sTime.plusMinutes(6 + i);

                        List<ScenarioSessionDecision> decs = List.of(
                                        ScenarioSessionDecision.builder()
                                                        .stepIndex(1)
                                                        .choiceId("RISK_S1_C1")
                                                        .executedPrice(new BigDecimal("100.0000"))
                                                        .resultPnl(new BigDecimal("500.0000"))
                                                        .riskScoreAtDecision(new BigDecimal("10.00"))
                                                        .ruleMet(true)
                                                        .decisionTime(sTime.plusMinutes(2))
                                                        .build(),
                                        ScenarioSessionDecision.builder()
                                                        .stepIndex(2)
                                                        .choiceId("RISK_S2_C1")
                                                        .executedPrice(new BigDecimal("102.5000"))
                                                        .resultPnl(new BigDecimal("800.0000"))
                                                        .riskScoreAtDecision(new BigDecimal(d[4]))
                                                        .ruleMet(true)
                                                        .decisionTime(sTime.plusMinutes(4))
                                                        .build()
                        );

                        scenarioSessionRepository.save(ScenarioSession.builder()
                                        .user(u)
                                        .scenarioCode("EXERCISE_RISK_SIZING")
                                        .seed(50000L + i)
                                        .currentStep(3)
                                        .initialBalance(new BigDecimal("100000.0000"))
                                        .currentBalance(new BigDecimal("100000.0000").add(new BigDecimal(d[5])))
                                        .finalBalance(new BigDecimal("100000.0000").add(new BigDecimal(d[5])))
                                        .profitLoss(new BigDecimal(d[5]))
                                        .riskScore(new BigDecimal(d[4]))
                                        .finalScore(new BigDecimal(d[3]))
                                        .status(ScenarioSessionStatus.COMPLETED)
                                        .startedAt(sTime)
                                        .completedAt(cTime)
                                        .feedback("Session demo de defi hebdomadaire")
                                        .decisions(decs)
                                        .build());
                }
        }

        private List<QuizAttemptAnswer> buildSampleAnswers(List<Question> questions, int correctCount) {
                List<QuizAttemptAnswer> answers = new java.util.ArrayList<>();
                for (int i = 0; i < questions.size(); i++) {
                        Question q = questions.get(i);
                        boolean correct = i < correctCount;
                        AnswerChoice selected = correct
                                        ? q.getCorrectOption()
                                        : (q.getCorrectOption() == AnswerChoice.A ? AnswerChoice.B : AnswerChoice.A);
                        answers.add(QuizAttemptAnswer.builder()
                                        .questionId(q.getId())
                                        .selectedOption(selected)
                                        .isCorrect(correct)
                                        .build());
                }
                return answers;
        }

        private void seedCompletedDemoLearner() {
                User expertLearner = userRepository.findByEmail("expert.learner@esprit.tn").orElse(null);
                if (expertLearner == null) return;

                LearningPath path = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED).stream()
                                .filter(candidate -> "Trading Academy : Fondations de Salle de Marche"
                                                .equalsIgnoreCase(candidate.getTitle()))
                                .findFirst()
                                .orElse(null);
                if (path == null) return;

                if (enrollmentRepository.findByUserIdAndPathId(expertLearner.getId(), path.getId()).isPresent()) {
                        return;
                }

                LocalDateTime now = LocalDateTime.now();
                List<Course> publishedCourses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(
                                path.getId(), PublishStatus.PUBLISHED);

                Set<Lesson> allCompletedLessons = new HashSet<>();
                for (Course c : publishedCourses) {
                        List<Lesson> lessons = lessonRepository.findByCourseIdOrderByPositionAsc(c.getId());
                        allCompletedLessons.addAll(lessons);

                        // Pass the quiz for this course if exists
                        quizRepository.findByCourseId(c.getId()).ifPresent(quiz -> {
                                List<Question> questions = questionRepository.findByQuizIdOrderByIdAsc(quiz.getId());
                                quizAttemptRepository.save(QuizAttempt.builder()
                                                .user(expertLearner)
                                                .quiz(quiz)
                                                .attemptNumber(1)
                                                .startedAt(now.minusDays(2))
                                                .expiresAt(now.minusDays(2).plusMinutes(20))
                                                .completedAt(now.minusDays(2).plusMinutes(10))
                                                .score(new BigDecimal("100.00"))
                                                .status(QuizAttemptStatus.PASSED)
                                                .shuffleSeed(99999L)
                                                .answers(buildSampleAnswers(questions, questions.size()))
                                                .build());
                        });

                        // Complete required scenario if defined
                        MarketScenarioCatalog.findRequiredScenarioForCourse(c).ifPresent(scenDef -> {
                                scenarioSessionRepository.save(ScenarioSession.builder()
                                                .user(expertLearner)
                                                .scenarioCode(scenDef.getCode())
                                                .seed(88888L)
                                                .currentStep(4)
                                                .initialBalance(new BigDecimal("100000.0000"))
                                                .currentBalance(new BigDecimal("106500.0000"))
                                                .finalBalance(new BigDecimal("106500.0000"))
                                                .profitLoss(new BigDecimal("6500.0000"))
                                                .riskScore(new BigDecimal("8.00"))
                                                .finalScore(new BigDecimal("96.50"))
                                                .status(ScenarioSessionStatus.COMPLETED)
                                                .startedAt(now.minusDays(2))
                                                .completedAt(now.minusDays(2).plusMinutes(15))
                                                .feedback("Validation parfaite de la simulation !")
                                                .build());
                        });
                }

                enrollmentRepository.save(Enrollment.builder()
                                .user(expertLearner)
                                .path(path)
                                .enrollmentDate(now.minusDays(7))
                                .completedAt(now.minusDays(1))
                                .certifiedAt(now.minusDays(1))
                                .status(ProgressStatus.COMPLETED)
                                .progress(new BigDecimal("100.00"))
                                .completedLessons(allCompletedLessons)
                                .build());
                log.info("Apprenant certifie de demo (expert.learner@esprit.tn) initialise avec succes a 100%.");
        }
}
