package tn.esprit.pi5eme.learning.coop;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.repository.UserRepository;

import java.util.Locale;
import java.util.Map;

@Component
@Slf4j
public class CoopWebSocketEventListener {

    private final TradingRoomService tradingRoomService;
    private final CoopMatchmakingService matchmakingService;
    private final UserRepository userRepository;

    public CoopWebSocketEventListener(
            TradingRoomService tradingRoomService,
            @Lazy CoopMatchmakingService matchmakingService,
            UserRepository userRepository) {
        this.tradingRoomService = tradingRoomService;
        this.matchmakingService = matchmakingService;
        this.userRepository = userRepository;
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Long userId = resolveUserId(accessor);
        if (userId != null) {
            tradingRoomService.markConnected(userId, false);
            matchmakingService.handlePlayerDisconnect(userId);
            log.debug("[WS] STOMP disconnection detected for userId={}", userId);
        }
    }

    private Long resolveUserId(StompHeaderAccessor accessor) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(WebSocketConfig.SESSION_USER_ID_ATTR) instanceof Long id) {
            return id;
        }
        if (accessor.getUser() instanceof Authentication auth && auth.getName() != null) {
            return userRepository.findByEmail(auth.getName().trim().toLowerCase(Locale.ROOT))
                    .map(User::getId)
                    .orElse(null);
        }
        return null;
    }
}
