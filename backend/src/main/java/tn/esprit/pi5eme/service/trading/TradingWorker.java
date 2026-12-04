package tn.esprit.pi5eme.service.trading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import tn.esprit.pi5eme.event.*;

@Component @RequiredArgsConstructor @Slf4j
public class TradingWorker implements ApplicationRunner {
    private final TradingService trading;
    @Override public void run(ApplicationArguments args) { trading.initialize(); recover(); }
    @Scheduled(fixedDelayString="${app.trading.reconcile-ms:5000}")
    public void recover() {
        for(String id:trading.pendingIds()) {
            try { trading.process(id); }
            catch(RuntimeException e) { log.warn("Trading order {} will be retried: {}",id,e.getClass().getSimpleName()); }
        }
    }
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void quotes(QuotesUpdatedEvent event) { recover(); }
    @TransactionalEventListener(phase=TransactionPhase.AFTER_COMMIT)
    public void sessionClosed(SessionClosedEvent event) { recover(); }
}
