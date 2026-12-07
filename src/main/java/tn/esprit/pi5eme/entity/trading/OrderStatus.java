package tn.esprit.pi5eme.entity.trading;
public enum OrderStatus {
    PENDING, PARTIALLY_FILLED, FILLED, CANCELLED, EXPIRED, REJECTED;
    public boolean active() { return this == PENDING || this == PARTIALLY_FILLED; }
}
