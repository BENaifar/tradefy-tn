package tn.esprit.pi5eme.event;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Pushes a new offer to the follower's private topic {@code /topic/copy/{userId}}. Only the fact and the details
 * of the offer travel here; nothing is executed from a message. The topic name is derived from the recipient's
 * own id, and offers are only ever read back through authenticated REST calls.
 */
@Component
@RequiredArgsConstructor
public class CopyOfferBroadcaster {

    private final SimpMessagingTemplate template;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(CopyOfferCreatedEvent e) {
        template.convertAndSend("/topic/copy/" + e.followerUserId(), e);
    }
}
