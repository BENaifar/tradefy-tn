package tn.esprit.pi5eme;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

// Properties classes (MarketData, Portfolio, Trading...) are registered via @ConfigurationPropertiesScan.
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class Pi5emeApplication {

    public static void main(String[] args) {
        SpringApplication.run(Pi5emeApplication.class, args);
    }

}
