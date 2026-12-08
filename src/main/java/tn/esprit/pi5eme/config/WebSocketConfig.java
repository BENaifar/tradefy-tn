package tn.esprit.pi5eme.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Market-data STOMP endpoint ({@code /ws}) used for live quotes ({@code /topic/quotes/**})
 * and trading notifications.
 *
 * <p>The message broker itself ({@code /topic}, {@code /queue}, {@code /user}), the
 * {@code @EnableWebSocketMessageBroker} switch and the JWT check on STOMP CONNECT are
 * owned by {@link tn.esprit.pi5eme.learning.coop.WebSocketConfig}; Spring applies that
 * configuration to every registered endpoint, including this one. This class only adds
 * the endpoint, so the CO-OP rooms, matchmaking and duels keep their broker setup.</p>
 */
@Configuration("marketWebSocketConfig")
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*");
    }
}
