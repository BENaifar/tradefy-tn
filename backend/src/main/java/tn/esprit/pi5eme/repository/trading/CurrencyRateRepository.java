package tn.esprit.pi5eme.repository.trading;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.pi5eme.entity.trading.CurrencyRate;

public interface CurrencyRateRepository extends JpaRepository<CurrencyRate, String> {}
