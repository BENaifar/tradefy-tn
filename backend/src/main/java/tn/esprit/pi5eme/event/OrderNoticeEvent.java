package tn.esprit.pi5eme.event;

import tn.esprit.pi5eme.dto.trading.TradingDtos.OrderView;

/** An order ended with at least one unit traded, or its stop-loss was triggered. */
public record OrderNoticeEvent(OrderView order, boolean stopTriggered) {}
