package tn.esprit.pi5eme.service.portfolio;

import tn.esprit.pi5eme.dto.portfolio.TradePreviewResponse;
import tn.esprit.pi5eme.dto.portfolio.TradeRequest;
import tn.esprit.pi5eme.dto.portfolio.TradeResultResponse;
import tn.esprit.pi5eme.entity.portfolio.OrderSide;

/** Virtual market orders filled instantly at the latest stored quote. No order ever leaves this server. */
public interface IVirtualTradingService {

    /**
     * Estimate without side effects (apart from creating the user's portfolio on first use).
     *
     * @throws tn.esprit.pi5eme.exception.ResourceNotFoundException      unknown ticker
     * @throws tn.esprit.pi5eme.exception.InstrumentNotTradableException inactive instrument
     * @throws tn.esprit.pi5eme.exception.MarketDataUnavailableException no usable quote
     */
    TradePreviewResponse preview(Long userId, String ticker, OrderSide side, long quantity);

    /**
     * Execute atomically: either cash, position and ledger are all updated, or nothing is.
     *
     * @throws tn.esprit.pi5eme.exception.StaleQuoteException            market open and quote too old
     * @throws tn.esprit.pi5eme.exception.InsufficientFundsException     BUY above available cash
     * @throws tn.esprit.pi5eme.exception.InsufficientHoldingsException  SELL above available shares
     * @throws org.springframework.orm.ObjectOptimisticLockingFailureException concurrent change of the portfolio
     */
    TradeResultResponse execute(Long userId, TradeRequest request);
}
