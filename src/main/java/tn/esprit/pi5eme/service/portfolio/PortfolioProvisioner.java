package tn.esprit.pi5eme.service.portfolio;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.TransactionType;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Every portfolio service starts with getOrCreate(userId).
 * <p>
 * For a normal user (a row exists in {@code users}) the portfolio and its initial-deposit ledger row are
 * created inside the caller's transaction, after locking the user row: a request that later fails rolls the
 * portfolio back with it, and concurrent first page loads are serialised on that lock.
 * <p>
 * A caller may also provision a portfolio for an id with no user row (test data, migrated data). Nothing can be
 * locked then, so creation runs in its own transaction ({@link PortfolioCreator}): the first one commits, the
 * others hit the unique key on user_id, and every caller then reads the committed portfolio back.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PortfolioProvisioner {

    private final UserRepository users;
    private final PortfolioRepository portfolioRepository;
    private final PortfolioTransactionRepository transactionRepository;
    private final PortfolioCreator creator;
    private final PortfolioProperties props;
    private final Clock clock;

    @Transactional
    public Portfolio getOrCreate(Long userId) {
        Optional<Portfolio> existing = portfolioRepository.findByUserId(userId);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (users.existsById(userId)) {
            users.lockForPortfolio(userId);
            // Locking read: under REPEATABLE READ a plain re-read would reuse the old snapshot and miss
            // the portfolio created by the concurrent request that held the lock (duplicate key on user_id).
            return portfolioRepository.findByUserIdForUpdate(userId).orElseGet(() -> create(userId));
        }
        try {
            creator.create(userId);
        } catch (DataIntegrityViolationException e) {
            log.debug("Portfolio of user {} was created by a concurrent request", userId);
        }
        return portfolioRepository.findByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Portfolio of user " + userId + " could not be created"));
    }

    private Portfolio create(Long userId) {
        BigDecimal capital = MoneyUtils.money(props.getInitialCapital());
        Portfolio p = portfolioRepository.save(Portfolio.builder()
                .userId(userId)
                .initialCapital(capital)
                .cashBalance(capital)
                .netContributions(capital)
                .build());
        transactionRepository.save(PortfolioTransaction.builder()
                .portfolio(p)
                .type(TransactionType.INITIAL_DEPOSIT)
                .grossAmount(capital)
                .netAmount(capital)
                .cashBalanceAfter(capital)
                .note("Initial capital")
                .executedAt(Instant.now(clock))
                .build());
        log.info("Portfolio created for user {} with {} TND", userId, capital);
        return p;
    }
}
