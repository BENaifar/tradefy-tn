package tn.esprit.pi5eme.service.copytrading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.copytrading.CopyCommission;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionAccount;
import tn.esprit.pi5eme.entity.copytrading.CopyCommissionStatus;
import tn.esprit.pi5eme.entity.copytrading.MasterTraderProfile;
import tn.esprit.pi5eme.entity.portfolio.Portfolio;
import tn.esprit.pi5eme.event.PortfolioChangedEvent;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionAccountRepository;
import tn.esprit.pi5eme.repository.copytrading.CopyCommissionRepository;
import tn.esprit.pi5eme.repository.copytrading.MasterTraderProfileRepository;
import tn.esprit.pi5eme.repository.portfolio.PortfolioRepository;
import tn.esprit.pi5eme.util.MoneyUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Performance commissions on copied positions, with a high-water mark per follower/master pair.
 * <p>
 * The billable base is {@code cumulative realised profit - high-water mark}: a loss lowers the cumulative total,
 * so the profit already billed has to be earned again before anything new is charged. The deduction, the master
 * credit and the mark advance are written in one transaction; the commission row is unique per execution, so a
 * retried execution can never be billed twice.
 * <p>
 * Only virtual money moves: the follower's cash decreases, the master's separate earnings balance increases.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CopyCommissionService {

    private final MasterTraderProfileRepository masters;
    private final CopyCommissionAccountRepository accounts;
    private final CopyCommissionRepository commissions;
    private final PortfolioRepository portfolios;
    private final ApplicationEventPublisher publisher;
    private final Clock clock;

    /**
     * Bills the profit a copied SELL just realised. Must run inside the copy's transaction so that the sale,
     * the deduction and the credit stand or fall together.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public CopyCommission settle(Long followerUserId, Long masterUserId, Long subscriptionId, String executionId,
                                 String ticker, long quantity, BigDecimal realizedProfit, Portfolio portfolio) {
        if (executionId == null || commissions.existsBySourceExecutionId(executionId)) {
            if (executionId != null) {
                log.warn("Commission for execution {} already recorded: nothing billed again", executionId);
            }
            return null;
        }
        MasterTraderProfile master = masters.findByUserId(masterUserId).filter(MasterTraderProfile::isEnabled)
                .orElse(null);
        if (master == null) {
            return null;
        }
        Instant now = Instant.now(clock);
        CopyCommissionAccount account = lockedAccount(followerUserId, masterUserId);
        voidPending(followerUserId, masterUserId);

        BigDecimal profit = MoneyUtils.money(realizedProfit == null ? BigDecimal.ZERO : realizedProfit);
        BigDecimal cumulative = MoneyUtils.money(account.getCumulativeRealizedProfit().add(profit));
        account.setCumulativeRealizedProfit(cumulative);
        BigDecimal billable = MoneyUtils.money(cumulative.subtract(account.getHighWaterMark()));
        if (billable.signum() <= 0) {
            accounts.save(account);
            return null;
        }
        BigDecimal amount = MoneyUtils.money(billable.multiply(master.getPerformanceFeeRate()));
        if (amount.signum() <= 0) {
            accounts.save(account);
            return null;
        }

        CopyCommission row = CopyCommission.builder()
                .followerUserId(followerUserId).masterUserId(masterUserId).subscriptionId(subscriptionId)
                .sourceExecutionId(executionId).ticker(ticker).quantity(quantity)
                .realizedProfit(profit).billableProfit(billable).rate(master.getPerformanceFeeRate()).amount(amount)
                .status(CopyCommissionStatus.PENDING)
                .highWaterMarkBefore(account.getHighWaterMark()).highWaterMarkAfter(account.getHighWaterMark())
                .createdAt(now).build();
        if (portfolio.getAvailableCash().compareTo(amount) < 0) {
            row.setNote("Owed: available cash is below the commission");
            commissions.save(row);
            accounts.save(account);
            log.info("Commission {} TND pending for follower {} (cash committed elsewhere)", amount, followerUserId);
            return row;
        }
        pay(row, account, master, portfolio, now);
        return row;
    }

    /** Retries owed commissions whose cash has since become available; voids those a later bill superseded. */
    @Transactional
    public int retryPending() {
        int paid = 0;
        List<CopyCommission> pending = commissions.findByStatus(CopyCommissionStatus.PENDING);
        for (CopyCommission row : pending) {
            CopyCommissionAccount account = accounts
                    .findForUpdate(row.getFollowerUserId(), row.getMasterUserId()).orElse(null);
            if (account == null) {
                continue;
            }
            if (account.getHighWaterMark().compareTo(row.getHighWaterMarkBefore()) != 0) {
                row.setStatus(CopyCommissionStatus.VOIDED);
                row.setNote("Superseded by a later settlement");
                commissions.save(row);
                continue;
            }
            Portfolio portfolio = portfolios.findByUserId(row.getFollowerUserId()).orElse(null);
            MasterTraderProfile master = masters.findByUserId(row.getMasterUserId()).orElse(null);
            if (portfolio == null || master == null || !master.isEnabled()
                    || portfolio.getAvailableCash().compareTo(row.getAmount()) < 0) {
                continue;
            }
            pay(row, account, master, portfolio, Instant.now(clock));
            paid++;
        }
        return paid;
    }

    private void pay(CopyCommission row, CopyCommissionAccount account, MasterTraderProfile master,
                     Portfolio portfolio, Instant now) {
        BigDecimal amount = row.getAmount();
        // The commission has its own append-only ledger (rate, billable base, HWM before/after). It is a fee on the
        // copy relationship, not a trade, so it is deliberately not written to the trading ledger.
        portfolio.setCashBalance(MoneyUtils.money(portfolio.getCashBalance().subtract(amount)));
        portfolios.save(portfolio);

        MasterTraderProfile locked = masters.findByUserIdForUpdate(master.getUserId()).orElse(master);
        locked.setEarningsBalance(MoneyUtils.money(locked.getEarningsBalance().add(amount)));
        masters.save(locked);

        BigDecimal hwmAfter = MoneyUtils.money(row.getHighWaterMarkBefore().add(row.getBillableProfit()));
        account.setHighWaterMark(hwmAfter);
        account.setTotalCharged(MoneyUtils.money(account.getTotalCharged().add(amount)));
        accounts.save(account);

        row.setStatus(CopyCommissionStatus.SETTLED);
        row.setHighWaterMarkAfter(hwmAfter);
        row.setSettledAt(now);
        row.setNote(null);
        commissions.save(row);
        publisher.publishEvent(new PortfolioChangedEvent(portfolio.getUserId(), portfolio.getId(), "COMMISSION"));
        log.info("Commission settled: follower={} master={} {} TND on {} TND above HWM", row.getFollowerUserId(),
                row.getMasterUserId(), amount, row.getBillableProfit());
    }

    private CopyCommissionAccount lockedAccount(Long followerUserId, Long masterUserId) {
        return accounts.findForUpdate(followerUserId, masterUserId)
                .orElseGet(() -> accounts.saveAndFlush(CopyCommissionAccount.builder()
                        .followerUserId(followerUserId).masterUserId(masterUserId).build()));
    }

    /** A newer settlement recomputes the whole billable amount, so an older owed row must never be paid too. */
    private void voidPending(Long followerUserId, Long masterUserId) {
        for (CopyCommission pending : commissions.findByFollowerUserIdAndMasterUserIdAndStatus(
                followerUserId, masterUserId, CopyCommissionStatus.PENDING)) {
            pending.setStatus(CopyCommissionStatus.VOIDED);
            pending.setNote("Superseded by a later settlement");
            commissions.save(pending);
        }
    }
}
