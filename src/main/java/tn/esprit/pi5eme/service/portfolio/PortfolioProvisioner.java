package tn.esprit.pi5eme.service.portfolio;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.config.PortfolioProperties;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.entity.portfolio.PortfolioTransaction;
import tn.esprit.pi5eme.entity.portfolio.TransactionType;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioTransactionRepository;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

/** Every portfolio service starts with getOrCreate(userId). */
@Component
@RequiredArgsConstructor
@Slf4j
public class PortfolioProvisioner {

    private final UserRepository users;
    private final PortfolioRepository portfolioRepository;
    private final PortfolioTransactionRepository transactionRepository;
    private final PortfolioProperties props;
    private final Clock clock;

    @Transactional
    public Portfolio getOrCreate(Long userId) {
        return portfolioRepository.findByUserId(userId).orElseGet(() -> {
            users.lockForPortfolio(userId);
            // Locking read: under REPEATABLE READ a plain re-read would reuse the old snapshot and miss
            // the portfolio created by the concurrent request that held the lock (duplicate key on user_id).
            return portfolioRepository.findByUserIdForUpdate(userId).orElseGet(() -> create(userId));
        });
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
