package tn.esprit.pi5eme.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tn.esprit.pi5eme.config.MarketDataProperties;

import java.time.Clock;
import java.time.ZonedDateTime;

/** Runs {@link SessionCatchUp} a minute after startup and then every hour. */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SessionCatchUpScheduler {

    private final SessionCatchUp catchUp;
    private final MarketDataProperties props;
    private final Clock clock;

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1H")
    public void check() {
        if (!props.isSessionCatchUpEnabled()) {
            return;
        }
        try {
            catchUp.run(ZonedDateTime.now(clock));
        } catch (RuntimeException e) {
            log.error("Session catch-up failed", e);
        }
    }
}
