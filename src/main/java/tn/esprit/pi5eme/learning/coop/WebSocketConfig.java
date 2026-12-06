package tn.esprit.pi5eme.learning.coop;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.repository.UserRepository;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Configuration
@EnableWebSocketMessageBroker
@Slf4j
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    static final String SESSION_USER_ID_ATTR = "coopUserId";
    private static final String CLAIM_TOKEN_TYPE = "type";
    private static final String TYPE_REFRESH = "REFRESH";
    private static final Pattern ROOM_TOPIC_PATTERN = Pattern.compile("^/topic/room/([^/]+)(?:/.*)?$");
    private static final Pattern DUEL_TOPIC_PATTERN = Pattern.compile("^/topic/duel/([^/]+)(?:/.*)?$");

    private final UserRepository userRepository;
    private final TradingRoomService tradingRoomService;
    private final CoopDuelService coopDuelService;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.cors.allowed-origins:http://localhost:4200}")
    private String allowedOrigins;

    public WebSocketConfig(
            UserRepository userRepository,
            @Lazy TradingRoomService tradingRoomService,
            @Lazy CoopDuelService coopDuelService) {
        this.userRepository = userRepository;
        this.tradingRoomService = tradingRoomService;
        this.coopDuelService = coopDuelService;
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic", "/queue");
        config.setApplicationDestinationPrefixes("/app");
        config.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();

        // WebSocket natif pour @stomp/stompjs (evite les problemes de polyfill SockJS sous Angular 18)
        registry.addEndpoint("/ws-coop")
                .setAllowedOrigins(origins.toArray(new String[0]));
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null) {
                    return message;
                }

                if (StompCommand.CONNECT.equals(accessor.getCommand())) {
                    List<String> authHeaders = accessor.getNativeHeader("Authorization");
                    if (authHeaders == null || authHeaders.isEmpty()) {
                        log.warn("[WS] Tentative de connexion STOMP sans en-tete Authorization");
                        throw new SecurityException("Token JWT requis pour la connexion WebSocket.");
                    }
                    String authHeader = authHeaders.get(0);
                    if (!authHeader.startsWith("Bearer ")) {
                        throw new SecurityException("Format de token invalide.");
                    }
                    String token = authHeader.substring(7);
                    Claims claims = parseAndValidateAccessClaims(token);
                    String email = claims.getSubject();
                    if (email == null || email.isBlank()) {
                        throw new SecurityException("Token JWT invalide (sujet manquant).");
                    }

                    User user = userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT))
                            .orElseThrow(() -> new SecurityException("Compte utilisateur introuvable."));
                    if (!user.isEnabled() || !user.isAccountNonLocked()) {
                        throw new SecurityException("Compte utilisateur desactive ou verrouille.");
                    }

                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            user.getEmail(),
                            null,
                            List.of(new SimpleGrantedAuthority(user.getRole().name())));
                    accessor.setUser(auth);

                    Map<String, Object> attrs = accessor.getSessionAttributes();
                    if (attrs != null) {
                        attrs.put(SESSION_USER_ID_ATTR, user.getId());
                    }

                    tradingRoomService.markConnected(user.getId(), true);
                    log.debug("[WS] Connexion STOMP authentifiee pour {}", user.getEmail());
                } else if (StompCommand.SUBSCRIBE.equals(accessor.getCommand())) {
                    if (!(accessor.getUser() instanceof Authentication auth) || !auth.isAuthenticated()) {
                        throw new SecurityException("Utilisateur non authentifie pour l'abonnement STOMP.");
                    }
                    String destination = accessor.getDestination();
                    if (destination != null) {
                        Matcher matcher = ROOM_TOPIC_PATTERN.matcher(destination);
                        if (matcher.matches()) {
                            Long userId = resolveUserId(accessor, auth);
                            String roomId = matcher.group(1);
                            if (userId == null || !tradingRoomService.isUserMemberOfRoom(userId, roomId)) {
                                log.warn("[WS] Abonnement refuse pour userId={} sur {}", userId, destination);
                                throw new SecurityException("Acces refuse a la salle : " + roomId);
                            }
                        }
                        Matcher duelMatcher = DUEL_TOPIC_PATTERN.matcher(destination);
                        if (duelMatcher.matches()) {
                            Long userId = resolveUserId(accessor, auth);
                            String duelId = duelMatcher.group(1);
                            if (userId == null || !coopDuelService.isUserMemberOfDuel(userId, duelId)) {
                                log.warn("[WS] Abonnement Duel refuse pour userId={} sur {}", userId, destination);
                                throw new SecurityException("Acces refuse au duel : " + duelId);
                            }
                        }
                    }
                }
                return message;
            }
        });
    }

    private Claims parseAndValidateAccessClaims(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
            if (TYPE_REFRESH.equals(tokenType)) {
                throw new SecurityException("Un refresh token ne peut pas ouvrir de session WebSocket.");
            }
            return claims;
        } catch (SecurityException se) {
            throw se;
        } catch (Exception e) {
            log.warn("[WS] Token JWT WebSocket invalide ou expire: {}", e.getMessage());
            throw new SecurityException("Token JWT invalide ou expire.");
        }
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtSecret);
        } catch (Exception e) {
            keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    private Long resolveUserId(StompHeaderAccessor accessor, Authentication auth) {
        Map<String, Object> attrs = accessor.getSessionAttributes();
        if (attrs != null && attrs.get(SESSION_USER_ID_ATTR) instanceof Long id) {
            return id;
        }
        return userRepository.findByEmail(auth.getName().trim().toLowerCase(Locale.ROOT))
                .map(User::getId)
                .orElse(null);
    }
}
