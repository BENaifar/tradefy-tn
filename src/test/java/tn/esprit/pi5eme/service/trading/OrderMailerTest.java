package tn.esprit.pi5eme.service.trading;

import org.junit.jupiter.api.Test;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import tn.esprit.pi5eme.dto.trading.TradingDtos.OrderView;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;
import tn.esprit.pi5eme.entity.trading.*;
import tn.esprit.pi5eme.event.OrderNoticeEvent;
import tn.esprit.pi5eme.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OrderMailerTest {
    final JavaMailSender mail = mock(JavaMailSender.class);
    final UserRepository users = mock(UserRepository.class);
    final OrderMailer mailer = new OrderMailer(mail, users);
    final User user = User.builder().firstName("Demo").email("demo@example.test").build();
    final OrderView order = new OrderView("o1", 7L, "EURTND", OrderSide.BUY, OrderType.MARKET, TimeInForce.DAY, OrderStatus.FILLED,
        10, 10, 0, null, new BigDecimal("3.100"), null, new BigDecimal("3.350"), new BigDecimal("0.134"), null, null, null, "FILLED", null, false, null);

    @Test void filledOrderEmailShowsWhatWasPaid() {
        SimpleMailMessage m = mailer.message(user, new OrderNoticeEvent(order, false));
        assertArrayEquals(new String[] {"demo@example.test"}, m.getTo());
        assertEquals("Tradefy: BUY 10 EURTND filled", m.getSubject());
        assertTrue(m.getText().contains("Total paid: 33.634 TND"), m.getText());
        assertTrue(mailer.message(user, new OrderNoticeEvent(order, true)).getSubject().contains("stop-loss"));
    }
    @Test void mailFailureNeverReachesTheTrade() {
        when(users.findById(7L)).thenReturn(Optional.of(user));
        doThrow(new MailSendException("down")).when(mail).send(any(SimpleMailMessage.class));
        assertDoesNotThrow(() -> mailer.on(new OrderNoticeEvent(order, false)));
        verify(mail, timeout(2000)).send(any(SimpleMailMessage.class));
    }
}
