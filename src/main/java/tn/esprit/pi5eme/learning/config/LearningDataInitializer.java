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
                        log.info("Learning catalogue empty: demo data remains disabled.");
                        return;
                }
                if (learningPathRepository.count() == 0) {
                        log.info("Initialising the Trading Academy training catalogue...");

                        // 1. Parcours Fondamental
                        LearningPath path1 = learningPathRepository.save(LearningPath.builder()
                                        .title("Trading Academy: Trading Floor Foundations")
                                        .description("A certified professional path to master market microstructure and risk management.")
                                        .level(DifficultyLevel.BEGINNER)
                                        .status(PublishStatus.PUBLISHED)
                                        .build());

                        // 2. Cours 1 : Microstructure (Position 1, debloque d'office)
                        Course course1 = courseRepository.save(Course.builder()
                                        .code("COURSE_MARKET_BASICS")
                                        .title("Market Microstructure and the Order Book")
                                        .description("How the order book works, price dynamics, spread and slippage.")
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .duration(45)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(1)
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Order Book Mechanics and Liquidity")
                                        .content("The order book continuously centralises buying intentions (Bid) and selling intentions (Ask). The best Bid is the highest price a buyer is willing to pay.")
                                        .resourceUrl("https://academy.esprit.tn/resources/order_book_guide.pdf")
                                        .position(1)
                                        .course(course1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Limit Orders vs Market Orders")
                                        .content("A market order executes immediately at the best available price but consumes liquidity. A limit order adds liquidity to the book.")
                                        .resourceUrl("https://academy.esprit.tn/resources/orders_cheatsheet.pdf")
                                        .position(2)
                                        .course(course1)
                                        .build());

                        Quiz quiz1 = quizRepository.save(Quiz.builder()
                                        .title("Assessment: Microstructure and the Order Book")
                                        .duration(15)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course1)
                                        .build());

                        // 6 questions pour MARKET_BASICS (Difficultes variees)
                        questionRepository.save(Question.builder()
                                        .content("What does the spread represent in an order book?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("The spread is the exact difference between the lowest price at which a seller agrees to sell (Ask) and the highest price a buyer offers (Bid).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("The average traded volume")
                                        .optionB("The gap between the best selling price (Ask) and the best buying price (Bid)")
                                        .optionC("The amount of brokerage commissions")
                                        .optionD("The asset's daily volatility")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Which order adds liquidity to the order book?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("A limit order rests in the order book while it waits for a counterparty, so it provides liquidity (Maker).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("The market order")
                                        .optionB("The triggered stop-loss order")
                                        .optionC("The limit order")
                                        .optionD("The cancellation order")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What is the impact of a large, aggressive market order?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("A large aggressive order consumes the available liquidity across several price levels, causing the price to slip (slippage).")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("It tightens the spread")
                                        .optionB("It causes slippage by consuming several levels of the book")
                                        .optionC("It must be executed at the previous day's closing price")
                                        .optionD("It cancels pending limit orders")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("In an equity or currency market, what does 'market depth' refer to?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Depth measures the total volume of limit orders resting at different price levels above the Ask and below the Bid.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("The total number of listed instruments")
                                        .optionB("The quantity of securities available to buy and sell at different price levels")
                                        .optionC("The maximum price range allowed in a single session")
                                        .optionD("The percentage of leveraged positions")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What is 'spoofing' order book manipulation?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Spoofing means placing large fake orders with no intention of executing them, in order to mislead other participants about buying or selling pressure.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("Placing large fake orders with no intention to execute, to distort the perception of liquidity")
                                        .optionB("Buying and selling the same asset simultaneously on two platforms to arbitrage")
                                        .optionC("Automatically closing a losing position")
                                        .optionD("Calculating the volume-weighted average price (VWAP)")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz1)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What happens during a 'liquidity grab' (stop hunt) below a key support?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Price briefly breaks the support to trigger retail traders' sell stop-losses, allowing institutional players to absorb that liquidity at a favourable price.")
                                        .skillCategory(SkillCategory.MARKET_BASICS)
                                        .optionA("The asset is permanently delisted")
                                        .optionB("A lower wick that triggers stop-loss orders before price sharply reclaims the support")
                                        .optionC("An automatic cut in policy rates")
                                        .optionD("The clearing house cancels buy orders")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz1)
                                        .build());

                        // 3. Cours 2 : Gestion du Risque (Position 2, necessite quiz 1 valide)
                        Course course2 = courseRepository.save(Course.builder()
                                        .code("COURSE_RISK_MANAGEMENT")
                                        .title("Risk and Money Management")
                                        .description("Mastering position sizing, stop-losses and the risk/reward ratio.")
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .duration(60)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(2)
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("The Golden Rule: 1% Risk per Trade")
                                        .content("Never risk more than 1% to 2% of your total capital on a single trade, however strong your conviction.")
                                        .resourceUrl("https://academy.esprit.tn/resources/risk_sizing_calculator.xlsx")
                                        .position(1)
                                        .course(course2)
                                        .build());

                        Quiz quiz2 = quizRepository.save(Quiz.builder()
                                        .title("Assessment: Advanced Risk Management")
                                        .duration(20)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course2)
                                        .build());

                        // 6 questions pour RISK_MANAGEMENT (Difficultes variees)
                        questionRepository.save(Question.builder()
                                        .content("On a EUR 100,000 account with a strict 1% risk-per-trade rule, what is your maximum acceptable loss?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("1% of EUR 100,000 equals a maximum accepted loss of EUR 1,000 on the trade if the stop-loss is hit.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("EUR 500")
                                        .optionB("EUR 1,000")
                                        .optionC("EUR 2,500")
                                        .optionD("EUR 10,000")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("If your capital is EUR 50,000 and you target a EUR 1,500 gain while risking EUR 500, what is your risk/reward ratio?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("The risk/reward ratio compares the expected gain (EUR 1,500) with the risk taken (EUR 500): a favourable 1:3 ratio.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("1:1")
                                        .optionB("1:2")
                                        .optionC("1:3 (potential gain three times the risk)")
                                        .optionD("3:1 (potential loss three times the gain)")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What does a trading account's 'maximum drawdown' measure?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Maximum drawdown measures the largest percentage decline from a capital peak to the following trough, before a recovery.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("The largest historical loss between the highest peak and the lowest trough")
                                        .optionB("The portfolio's average monthly return")
                                        .optionC("The annual amount of commissions paid to the broker")
                                        .optionD("The number of consecutive winning trades")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("Why is excessive leverage considered an accelerator of ruin?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("High leverage reduces the required margin: a minimal adverse move triggers a margin call and automatic liquidation.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("Because it artificially raises the central bank's policy rates")
                                        .optionB("Because a small adverse move is enough to wipe out the account's entire margin")
                                        .optionC("Because it prevents placing protective stop-loss orders")
                                        .optionD("Because it slows down the execution of limit orders")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("How do you calculate the optimal position size in shares for a EUR 500 risk, with an entry at EUR 50 and a stop-loss at EUR 48?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Risk per share = 50 - 48 = EUR 2. Number of shares = total risk / risk per share = 500 / 2 = 250 shares.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("100 shares")
                                        .optionB("250 shares (EUR 500 of risk / EUR 2 of risk per share)")
                                        .optionC("500 shares")
                                        .optionD("1,000 shares")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What disciplined response is essential after a streak of 4 consecutive losses?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("During a losing streak, risk discipline requires reducing position size per trade (or even taking a break) to avoid revenge trading.")
                                        .skillCategory(SkillCategory.RISK_MANAGEMENT)
                                        .optionA("Double the next position size to win it back quickly (martingale)")
                                        .optionB("Halve the position size and rigorously review adherence to the trading plan")
                                        .optionC("Remove the stop-loss to give the market more room")
                                        .optionD("Switch strategy and use maximum leverage on a highly volatile asset")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz2)
                                        .build());

                        // 4. Cours 3 : Les classes d'actifs (Position 3, necessite Cours 2 valide)
                        Course course3 = courseRepository.save(Course.builder()
                                        .code("COURSE_ASSET_CLASSES")
                                        .title("Asset Classes")
                                        .description("Mastering the four major financial asset classes (equities, bonds, commodities, currencies), correlations and portfolio diversification.")
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .duration(60)
                                        .status(PublishStatus.PUBLISHED)
                                        .position(3)
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .path(path1)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Equities: Ownership, Dividends and Valuation")
                                        .content("Shares represent an ownership stake in a company's capital. Their performance combines dividend payments and price appreciation, in exchange for volatility risk linked to the company's results and the economic cycle.")
                                        .resourceUrl("https://academy.esprit.tn/resources/equities_guide.pdf")
                                        .position(1)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Bonds (Fixed Income): Interest Rates, Coupon and Duration")
                                        .content("Bonds are debt securities issued by governments or companies. Their value on the secondary market moves inversely to interest rates according to their duration, while exposing the holder to the issuer's credit risk.")
                                        .resourceUrl("https://academy.esprit.tn/resources/fixed_income_duration.pdf")
                                        .position(2)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Commodities: Gold, Energy and Inflation Hedging")
                                        .content("Commodities include precious metals (gold, silver), energy (Brent/WTI oil, gas) and agricultural products. Historically, they have been a bulwark against inflation shocks and geopolitical tensions.")
                                        .resourceUrl("https://academy.esprit.tn/resources/commodities_inflation.pdf")
                                        .position(3)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Currencies (Forex): Exchange Rates, Rate Differentials and Central Banks")
                                        .content("The foreign exchange market (Forex) quotes currencies in pairs (e.g. EUR/USD, USD/JPY). Moves are driven by central bank policy rate differentials, relative inflation and safe-haven flows.")
                                        .resourceUrl("https://academy.esprit.tn/resources/forex_macro_drivers.pdf")
                                        .position(4)
                                        .course(course3)
                                        .build());

                        lessonRepository.save(Lesson.builder()
                                        .title("Crypto-Assets (Digital Assets): Blockchain, Bitcoin and Asymmetric Risk Management")
                                        .content("Crypto-assets are an emerging, decentralised asset class, characterised by continuous 24/7 trading and high volatility. Whether used as an alternative store of value (digital gold, in Bitcoin's case) or as the fuel of application ecosystems (Ethereum), investing in digital assets requires strict sizing (1 to 5% maximum allocation) and an understanding of technological and liquidity risks.")
                                        .resourceUrl("https://academy.esprit.tn/resources/crypto_risk_management.pdf")
                                        .position(5)
                                        .course(course3)
                                        .build());

                        Quiz quiz3 = quizRepository.save(Quiz.builder()
                                        .title("Assessment: Asset Classes and Diversification")
                                        .duration(20)
                                        .passingScore(new BigDecimal("75.00"))
                                        .course(course3)
                                        .build());

                        // 6 questions avec explications pour le cours "Asset Classes"
                        questionRepository.save(Question.builder()
                                        .content("What is the fundamental difference between a share and a bond?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("A share grants an ownership right in the capital and variable dividends, whereas a bond is a debt security entitling the holder to repayment of the principal and a contractual coupon.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("A share guarantees the capital invested, whereas a bond pays no interest")
                                        .optionB("A share is a variable-income ownership security, whereas a bond is a debt security")
                                        .optionC("A bond is listed only on the currency market")
                                        .optionD("There is no legal or financial difference between the two")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("How does the price of an existing fixed-rate bond change when market interest rates rise sharply?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.BEGINNER)
                                        .explanation("When new issues offer higher rates, older bonds with a lower coupon lose value: a bond's price moves inversely to interest rates.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("The bond's price mechanically falls because of the inverse price/yield relationship")
                                        .optionB("The bond's price rises in proportion to the rate increase")
                                        .optionC("A bond's price stays fixed on the secondary market until maturity")
                                        .optionD("The issuer automatically doubles the annual coupon")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("What role does gold (a precious commodity) traditionally play in a multi-asset allocation?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("Gold is a real asset with no issuer default risk, used as a safe haven during systemic crises and when fiat currencies lose purchasing power.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("Providing a quarterly dividend guaranteed by central banks")
                                        .optionB("Increasing currency risk on technology stocks")
                                        .optionC("Acting as a safe haven and a hedge against inflation and geopolitical crises")
                                        .optionD("Replacing short-term cash with no volatility at all")
                                        .correctOption(AnswerChoice.C)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("On the currency market (Forex), which macroeconomic factor supports a currency's appreciation against another?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.INTERMEDIATE)
                                        .explanation("A central bank rate hike attracts international capital flows seeking yield (carry trade), supporting demand for that currency.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("A lasting cut in policy rates towards zero")
                                        .optionB("A positive real interest rate differential backed by restrictive monetary policy")
                                        .optionC("Uncontrolled domestic hyperinflation")
                                        .optionD("The permanent closure of the trade balance")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("According to modern portfolio theory, how does diversification across asset classes reduce overall risk?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("By combining asset classes with low or negative correlation (e.g. equities, sovereign bonds, gold), the portfolio's overall volatility is lower than the weighted average of the individual volatilities.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("By combining asset classes with low or negative correlations to one another")
                                        .optionB("By concentrating 100% of the capital in shares from the same sector")
                                        .optionC("By choosing only assets with a perfect correlation of +1.0")
                                        .optionD("By removing every stop-loss order in the portfolio")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(quiz3)
                                        .build());

                        questionRepository.save(Question.builder()
                                        .content("During an energy inflation shock combined with rising rates, which asset class tends to outperform long-duration bonds?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(DifficultyLevel.ADVANCED)
                                        .explanation("Long-dated bonds take the full brunt of rising rates, while commodities (energy, metals) directly capture the rise in physical prices.")
                                        .skillCategory(SkillCategory.PORTFOLIO_MANAGEMENT)
                                        .optionA("30-year bonds with a zero fixed rate")
                                        .optionB("Real commodities (energy and precious metals)")
                                        .optionC("Negative-yield government bonds")
                                        .optionD("Over-indebted stocks with no pricing power")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(quiz3)
                                        .build());

                        // 5. Second parcours en statut DRAFT (avec 6 questions par skillCategory :
                        // TECHNICAL_ANALYSIS, FUNDAMENTAL_ANALYSIS, TRADING_PSYCHOLOGY)
                        seedSecondDraftPath();

                        // 6. Eleve de demo avec progression avancee, tentatives de quiz et sessions
                        // variees (reussies, ratees, abandonnees)
                        seedAdvancedDemoLearner(path1, course1, course2, course3, quiz1, quiz2, quiz3);

                        log.info("Trading Academy catalogue initialised successfully (2 paths including 1 DRAFT, 10 courses, 20 lessons, 10 quizzes, 52 questions, 1 advanced demo learner).");
                }
                // Also runs on existing databases so course additions appear without recreating the catalogue.
                seedAdditionalPublishedCourses();
                if (seedDemoData) {
                        seedCompletedDemoLearner();
                }
        }

        private void seedAdditionalPublishedCourses() {
                LearningPath path = learningPathRepository.findByStatusOrderByIdAsc(PublishStatus.PUBLISHED).stream()
                                .filter(candidate -> "Trading Academy: Trading Floor Foundations"
                                                .equalsIgnoreCase(candidate.getTitle()))
                                .findFirst()
                                .orElse(null);
                if (path == null) {
                        log.warn("Advanced courses skipped: the published foundations path was not found.");
                        return;
                }

                List<SeedCourse> additions = List.of(
                                new SeedCourse("COURSE_TREND_STRUCTURE", "Market Trend and Structure",
                                                "Read highs and lows, tell a trend from a range, then build a market hypothesis.",
                                                DifficultyLevel.BEGINNER, 45, SkillCategory.TECHNICAL_ANALYSIS,
                                                "Identifying a Trend", "An uptrend is characterised by generally rising highs and lows. A downtrend shows falling highs and lows. A series of moves with no clear direction is more likely a range.",
                                                "Support, Resistance and Invalidation", "Support and resistance are potential reaction zones, not guaranteed levels. A breakout must be assessed in its context and can be invalidated if price quickly moves back inside the zone.",
                                                List.of(
                                                                q("In a steady uptrend, what do successive lows generally do?", "Rising lows show that buyers are stepping in at progressively higher prices.", "They rise", "They fall", "They always stay the same", "They disappear", AnswerChoice.A),
                                                                q("A price oscillates between two bounds with no lasting progress. Which market regime best describes this situation?", "A horizontal oscillation between two zones is a range.", "An uptrend", "A range", "A downtrend", "No trading at all", AnswerChoice.B),
                                                                q("How should you treat a support level on a chart?", "A support is a zone of interest, not a guarantee that price will bounce.", "As a guaranteed bounce", "As a zone of interest to be confirmed", "As an automatic buy order", "As a higher resistance", AnswerChoice.B),
                                                                q("Which element most clearly invalidates a bullish breakout hypothesis?", "A quick move back below the breakout zone contradicts the continuation hypothesis.", "Acceleration above the zone", "A quick move back below the zone", "Confirmed volume", "A new high", AnswerChoice.B))),
                                new SeedCourse("COURSE_CANDLESTICK_PRICE_ACTION", "Candlesticks and Signal Confirmation",
                                                "Interpret candle bodies and wicks without mistaking a visual pattern for a certainty.",
                                                DifficultyLevel.BEGINNER, 45, SkillCategory.TECHNICAL_ANALYSIS,
                                                "Reading the Language of Candlesticks", "A candle's body represents the gap between the open and the close. The wicks show the extremes reached during the period. A candle must always be read in context.",
                                                "Confirmation and False Signals", "A reversal pattern alone is not enough to open a position. The level, the close, the volume and the risk of a false signal must be examined before any decision.",
                                                List.of(
                                                                q("What does the body of a candlestick represent?", "The body connects the period's opening price to its closing price.", "The high and the low", "The open and the close", "The total volume", "The spread only", AnswerChoice.B),
                                                                q("What do a candle's wicks mainly show?", "The wicks show the extreme prices reached during the period.", "The extreme prices reached", "The month's closing price", "The number of limit orders", "The guaranteed return", AnswerChoice.A),
                                                                q("A reversal candle appears on its own, far from any important level. What is the most prudent approach?", "A pattern alone is not enough; context and confirmation matter.", "Go in with all your capital", "Wait for confirmation and assess the risk", "Ignore the stop-loss", "Increase leverage", AnswerChoice.B),
                                                                q("Why can an intra-period breakout be a false signal?", "Price can break through a level and then close back inside the zone.", "Because a candle never has a close", "Because price can move back inside the zone before the close", "Because volume does not exist", "Because a support can never break", AnswerChoice.B))),
                                new SeedCourse("COURSE_PORTFOLIO_CONSTRUCTION", "Building a Diversified Portfolio",
                                                "Link allocation, diversification, correlations and rebalancing to a risk objective.",
                                                DifficultyLevel.INTERMEDIATE, 50, SkillCategory.PORTFOLIO_MANAGEMENT,
                                                "Allocation and Diversification", "Allocation spreads capital across asset categories according to an objective and a risk tolerance. Diversifying across several highly correlated assets may reduce risk less than you think.",
                                                "Correlation and Rebalancing", "Correlation measures how much two assets tend to move together. Rebalancing periodically brings the portfolio back to its target weights and must take costs and the time horizon into account.",
                                                List.of(
                                                                q("What is the main goal of diversifying across weakly correlated assets?", "Weakly correlated assets can reduce the portfolio's overall fluctuations.", "Guarantee a profit", "Reduce concentration and overall risk", "Eliminate all market risk", "Trade more often", AnswerChoice.B),
                                                                q("Two assets have a correlation close to +1. What can you infer?", "They tend to move in the same direction, so combining them diversifies less.", "They often move in the same direction", "They always move in opposite directions", "One of them is risk-free", "Their return is guaranteed", AnswerChoice.A),
                                                                q("What is portfolio rebalancing for?", "It brings position weights back to the defined allocation targets.", "Chasing every asset that rises", "Restoring the portfolio's target weights", "Guaranteeing that every position wins", "Replacing the risk plan", AnswerChoice.B),
                                                                q("What must you define before choosing an allocation?", "Objectives, time horizon and risk tolerance frame the allocation.", "The latest trendy asset", "The time horizon and risk tolerance", "The maximum guaranteed return", "The number of open charts", AnswerChoice.B))),
                                new SeedCourse("COURSE_TRADING_JOURNAL", "Trader Psychology and the Decision Journal",
                                                "Recognise biases, stick to a plan and learn from your decisions with a structured journal.",
                                                DifficultyLevel.BEGINNER, 40, SkillCategory.TRADING_PSYCHOLOGY,
                                                "Biases and Discipline", "FOMO pushes you to enter for fear of missing a move. Revenge pushes you to increase risk after a loss. Recognising them helps you interrupt an impulsive decision.",
                                                "Journal and Method Review", "A useful journal records the context, the thesis, the planned risk, the invalidation signal and adherence to the plan. The quality of a decision is measured by the method, not only by its outcome.",
                                                List.of(
                                                                q("FOMO mainly pushes a trader to...", "FOMO is the fear of missing a move, and it often leads to a rushed entry.", "Wait for a valid signal", "Enter for fear of missing the move", "Reduce exposure according to the plan", "Keep a journal", AnswerChoice.B),
                                                                q("What does revenge trading mean?", "The trader takes on extra risk to try to quickly recover a loss.", "Respecting a loss limit", "Increasing risk to recover a loss", "Diversifying one's portfolio", "Waiting for confirmation", AnswerChoice.B),
                                                                q("Which information makes a trading journal most useful?", "Recording the thesis, the risk and the invalidation signal makes the review actionable.", "Only the final profit", "The planned thesis, risk and invalidation", "The number of colours on the chart", "Other traders' predictions", AnswerChoice.B),
                                                                q("A decision made according to the plan ends in a loss. How should it be evaluated?", "A loss does not automatically make a decision taken with a consistent method a bad one.", "As a definite mistake", "By adherence to the plan and the risk, not only the PnL", "As a reason to double the next position", "As proof that the rules are useless", AnswerChoice.B)))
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
                        Quiz quiz = quizRepository.save(Quiz.builder().title("Assessment: " + seed.title())
                                        .duration(12).passingScore(new BigDecimal("75.00")).course(course).build());
                        seed.questions().forEach(question -> saveSeedQuestion(quiz, seed.skillCategory(), seed.difficulty(), question));
                        added++;
                }
                log.info("Learning catalogue: {} additional published courses added to path {}.", added, path.getTitle());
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
                                .title("Trading Academy: Quantitative Strategies, Macro and Psychology")
                                .description("An advanced path in preparation covering institutional technical analysis, macroeconomics and behavioural finance.")
                                .level(DifficultyLevel.ADVANCED)
                                .status(PublishStatus.DRAFT)
                                .build());

                // Cours DRAFT 1 : TECHNICAL_ANALYSIS (6 questions)
                Course taCourse = courseRepository.save(Course.builder()
                                .code("COURSE_TECHNICAL_ANALYSIS")
                                .title("Technical Analysis and Trend Structure")
                                .description("Identifying market structures, institutional moving averages and momentum divergences.")
                                .difficulty(DifficultyLevel.ADVANCED)
                                .duration(60)
                                .status(PublishStatus.DRAFT)
                                .position(1)
                                .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Market Structure (Higher Highs / Higher Lows) and Moving Averages")
                                .content("A healthy uptrend is characterised by rising highs and lows supported by the 20-period exponential moving average.")
                                .position(1)
                                .course(taCourse)
                                .build());

                Quiz taQuiz = quizRepository.save(Quiz.builder()
                                .title("Assessment: Technical Analysis and Trend Following")
                                .duration(20)
                                .passingScore(new BigDecimal("75.00"))
                                .course(taCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Technical Analysis Question #" + i
                                                        + ": Which signal confirms the continuation of an institutional uptrend?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("A controlled pullback to dynamic support with renewed buying volume confirms the bullish structure.")
                                        .skillCategory(SkillCategory.TECHNICAL_ANALYSIS)
                                        .optionA("An impulsive purchase below major resistance with no volume")
                                        .optionB("A pullback to dynamic support with a higher low and renewed volume")
                                        .optionC("A pronounced bearish divergence below resistance")
                                        .optionD("A bearish break of the 200-period moving average")
                                        .correctOption(AnswerChoice.B)
                                        .quiz(taQuiz)
                                        .build());
                }

                // Cours DRAFT 2 : FUNDAMENTAL_ANALYSIS (6 questions)
                Course faCourse = courseRepository.save(Course.builder()
                                .code("COURSE_FUNDAMENTAL_ANALYSIS")
                                .title("Fundamental Analysis and Monetary Policy")
                                .description("Macroeconomic assessment, central banks, inflation and asset valuation.")
                                .difficulty(DifficultyLevel.INTERMEDIATE)
                                .duration(50)
                                .status(PublishStatus.DRAFT)
                                .position(2)
                                .skillCategory(SkillCategory.FUNDAMENTAL_ANALYSIS)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Central Banks, Policy Rates and the Yield Curve")
                                .content("Central bank decisions (Fed, ECB) drive the cost of capital and the discount rate applied to future cash flows.")
                                .position(1)
                                .course(faCourse)
                                .build());

                Quiz faQuiz = quizRepository.save(Quiz.builder()
                                .title("Assessment: Fundamental Analysis and Macroeconomics")
                                .duration(20)
                                .passingScore(new BigDecimal("75.00"))
                                .course(faCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Fundamental Analysis Question #" + i
                                                        + ": What is the direct effect of a surprise policy rate hike on the discount rate?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("A policy rate hike raises the discount rate, which reduces the net present value of future cash flows.")
                                        .skillCategory(SkillCategory.FUNDAMENTAL_ANALYSIS)
                                        .optionA("It raises the discount rate and compresses valuation multiples")
                                        .optionB("It cancels public debt")
                                        .optionC("It guarantees an immediate rise in growth stocks")
                                        .optionD("It eliminates inflation instantly")
                                        .correctOption(AnswerChoice.A)
                                        .quiz(faQuiz)
                                        .build());
                }

                // Cours DRAFT 3 : TRADING_PSYCHOLOGY (6 questions)
                Course psyCourse = courseRepository.save(Course.builder()
                                .code("COURSE_TRADING_PSYCHOLOGY")
                                .title("Trader Psychology and Cognitive Biases")
                                .description("Emotional control, loss aversion bias, FOMO and revenge trading.")
                                .difficulty(DifficultyLevel.INTERMEDIATE)
                                .duration(45)
                                .status(PublishStatus.DRAFT)
                                .position(3)
                                .skillCategory(SkillCategory.TRADING_PSYCHOLOGY)
                                .path(draftPath)
                                .build());

                lessonRepository.save(Lesson.builder()
                                .title("Neutralising FOMO and Revenge Trading")
                                .content("Keeping a trading journal and following a predefined plan eliminate emotional decisions.")
                                .position(1)
                                .course(psyCourse)
                                .build());

                Quiz psyQuiz = quizRepository.save(Quiz.builder()
                                .title("Assessment: Psychology and Emotional Discipline")
                                .duration(15)
                                .passingScore(new BigDecimal("75.00"))
                                .course(psyCourse)
                                .build());

                for (int i = 1; i <= 6; i++) {
                        questionRepository.save(Question.builder()
                                        .content("Psychology Question #" + i
                                                        + ": Which bias pushes a trader to cut gains too early and let losses run?")
                                        .type(QuestionType.SINGLE_CHOICE)
                                        .difficulty(i <= 2 ? DifficultyLevel.BEGINNER
                                                        : (i <= 4 ? DifficultyLevel.INTERMEDIATE
                                                                        : DifficultyLevel.ADVANCED))
                                        .explanation("The disposition effect (reluctance to realise a certain loss) leads traders to hold losing positions too long.")
                                        .skillCategory(SkillCategory.TRADING_PSYCHOLOGY)
                                        .optionA("Pure informational efficiency")
                                        .optionB("The disposition effect and loss aversion")
                                        .optionC("Markowitz diversification")
                                        .optionD("Statistical arbitrage")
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
                                .feedback("Session abandoned by the learner. No XP awarded.")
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
                                .feedback("Practice scenario completed successfully!")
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
                                .feedback("Scenario not passed (score < 70%).")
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
                                .feedback("Practice scenario completed successfully!")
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
                                        .feedback("Weekly challenge demo session")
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
                                .filter(candidate -> "Trading Academy: Trading Floor Foundations"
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
                                                .feedback("Flawless simulation run!")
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
                log.info("Certified demo learner (expert.learner@esprit.tn) initialised successfully at 100%.");
        }
}
