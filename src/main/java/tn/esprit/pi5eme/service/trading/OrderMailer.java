package tn.esprit.pi5eme.service.trading;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import tn.esprit.pi5eme.dto.trading.TradingDtos.OrderView;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.event.OrderNoticeEvent;
import tn.esprit.pi5eme.repository.UserRepository;
import tn.esprit.pi5eme.util.MoneyUtils;
import java.math.BigDecimal;
import java.util.concurrent.*;

/** Emails the owner of an order. Runs after the trade is saved and in the background, so mail problems never block trading. */
@Component
@ConditionalOnProperty(name = "app.trading.email-enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class OrderMailer {
    private final JavaMailSender mail;
    private final UserRepository users;
    @Value("${app.trading.email-from:no-reply@tradefy.test}") private String from;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "order-mail");
        thread.setDaemon(true);
        return thread;
    });

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(OrderNoticeEvent event) {
        worker.execute(() -> {
            try {
                users.findById(event.order().userId()).ifPresent(user -> mail.send(message(user, event)));
            } catch (RuntimeException e) {
                log.warn("Email for order {} was not sent: {}", event.order().id(), e.getMessage());
            }
        });
    }

    SimpleMailMessage message(User user, OrderNoticeEvent event) {
        OrderView o = event.order();
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(user.getEmail());
        String body;
        if (event.stopTriggered()) {
            m.setSubject("Tradefy: stop-loss triggered on " + o.ticker());
            body = "Your stop-loss on " + o.ticker() + " was triggered at " + o.stopPrice() + " TND. "
                + "Tradefy is now selling " + o.remainingQuantity() + " unit(s).";
        } else {
            BigDecimal gross = MoneyUtils.money(o.averagePrice().multiply(BigDecimal.valueOf(o.filledQuantity())));
            boolean buy = o.side() == OrderSide.BUY;
            String outcome = o.remainingQuantity() == 0 ? "filled" : "partly filled";
            m.setSubject("Tradefy: " + o.side() + " " + o.filledQuantity() + " " + o.ticker() + " " + outcome);
            body = "Your order was " + outcome + " (" + o.filledQuantity() + " of " + o.quantity() + ").\n\n" + o.side() + " " + o.filledQuantity() + " " + o.ticker()
                + "\nAverage price: " + MoneyUtils.money(o.averagePrice()) + " TND"
                + "\nFees: " + MoneyUtils.money(o.totalFees()) + " TND"
                + "\n" + (buy ? "Total paid: " : "Total received: ")
                + MoneyUtils.money(buy ? gross.add(o.totalFees()) : gross.subtract(o.totalFees())) + " TND";
        }
        m.setText("Hello " + user.getFirstName() + ",\n\n" + body + "\n\nOrder " + o.id() + "\nThis is a simulation: no real money was used.");
        return m;
    }
}
