package tn.esprit.pi5eme.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import tn.esprit.pi5eme.entity.marketdata.DataStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app.marketdata")
@Getter
@Setter
public class MarketDataProperties {
    /** Provider used for the BVMT market: "bvmt" | "simulated". */
    private String provider = "bvmt";
    /**
     * When the routed provider fails, use the simulated provider instead. Off by default: simulated quotes are
     * always labelled SIMULATED, but they must never replace real data unless this is explicitly enabled.
     */
    private boolean fallbackToSimulated = false;
    private String bvmtUrl = "https://www.bvmt.com.tn/rest_api/rest/market/groups/11,12,52,95,99";
    private Duration pollInterval = Duration.ofSeconds(30);
    private Duration httpTimeout = Duration.ofSeconds(10);
    /** Attempts per BVMT request. Only network errors, 429 and 502/503/504 are retried. */
    private int bvmtMaxAttempts = 3;
    /** Wait before the 2nd attempt, doubled before each further attempt. */
    private Duration bvmtRetryBackoff = Duration.ofSeconds(1);
    /** BVMT website data is not a licensed real-time feed, so it is labelled DELAYED unless configured otherwise. */
    private DataStatus bvmtDataStatus = DataStatus.DELAYED;
    private boolean syncOnStartup = true;
    private boolean ignoreMarketHours = false;       // true = poll 24/7
    private LocalTime sessionOpen = LocalTime.of(9, 0);
    private LocalTime sessionClose = LocalTime.of(14, 10);
    private List<LocalDate> holidays = new ArrayList<>();
    private int intradayRetentionDays = 180;
    /**
     * Backup for the 14:15 end-of-session job: hourly, rebuild the last closed session's daily bars and portfolio
     * snapshots if they are missing (e.g. the server was down at 14:15).
     */
    private boolean sessionCatchUpEnabled = true;
    private BigDecimal simulatedVolatility = new BigDecimal("0.004"); // 0.4% per tick
    private Long simulatedSeed;                                         // optional, for reproducible tests
    /** Restart the simulation from real BVMT prices every 5 minutes (local demo). */
    private boolean simulatedFollowsReal = false;
    /**
     * Generate synthetic daily bars (source SIMULATED) for instruments with no history at all, so charts and
     * indicators work on a fresh database. Demo only: the local profile enables it; never on real data.
     */
    private boolean syntheticHistoryEnabled = false;
    /** Trading days of synthetic history per instrument (about one year by default). */
    private int syntheticHistoryDays = 250;
    /** Daily volatility of the synthetic random walk. */
    private BigDecimal syntheticHistoryVolatility = new BigDecimal("0.012");
}
