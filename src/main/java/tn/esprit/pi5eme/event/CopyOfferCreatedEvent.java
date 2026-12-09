package tn.esprit.pi5eme.event;

import tn.esprit.pi5eme.entity.portfolio.OrderSide;

import java.math.BigDecimal;
import java.time.Instant;

/** A copy offer was created for one follower; broadcast over STOMP once the trade transaction commits. */
public record CopyOfferCreatedEvent(Long offerId, Long followerUserId, Long masterUserId, String ticker, OrderSide side,
                                    long proposedQuantity, BigDecimal masterPrice, Instant expiresAt) {
}
