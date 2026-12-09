package tn.esprit.pi5eme.entity.marketdata;

/**
 * How current a price is, as far as its provider tells us.
 * REALTIME: licensed live feed. DELAYED: public or delayed feed. END_OF_DAY: closing prices only.
 * SIMULATED: synthetic prices, never real market data.
 */
public enum DataStatus { REALTIME, DELAYED, END_OF_DAY, SIMULATED }
