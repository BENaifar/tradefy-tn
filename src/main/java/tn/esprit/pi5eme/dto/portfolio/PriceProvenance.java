package tn.esprit.pi5eme.dto.portfolio;

import tn.esprit.pi5eme.entity.marketdata.DataStatus;

import java.time.Instant;

/**
 * Where the execution price of a virtual trade came from. Copied to the ledger row.
 *
 * @param note optional ledger note, e.g. for an after-hours fill
 */
public record PriceProvenance(String market, String source, DataStatus dataStatus, Instant quoteTimestamp,
                              String note) {}
