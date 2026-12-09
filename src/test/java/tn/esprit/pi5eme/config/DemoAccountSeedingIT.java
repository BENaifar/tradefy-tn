package tn.esprit.pi5eme.config;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import tn.esprit.pi5eme.repository.UserRepository;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Demo accounts with public passwords exist only where {@code app.seed-demo-data=true}, the destination
 * project's seeding switch (enabled in the test and local profiles).
 */
class DemoAccountSeedingIT {

    @Nested
    @SpringBootTest(properties = "app.seed-demo-data=false")
    class DisabledByDefault {
        @Autowired ApplicationContext context;
        @Autowired UserRepository users;

        @Test
        void noSeederAndNoDemoAccounts() {
            assertTrue(context.getBeansOfType(DataInitializer.class).isEmpty());
            assertFalse(users.existsByEmail("admin@esprit.tn"));
            assertFalse(users.existsByEmail("user@esprit.tn"));
        }
    }

    @Nested
    @SpringBootTest(properties = "app.seed-demo-data=true")
    class EnabledExplicitly {
        @Autowired UserRepository users;
        @Autowired PasswordEncoder encoder;

        @Test
        void seedsBothAccountsWithConfiguredPasswords() {
            var admin = users.findByEmail("admin@esprit.tn").orElseThrow();
            assertEquals("ROLE_ADMIN", admin.getRole().name());
            assertTrue(encoder.matches("Admin@123456", admin.getPassword()));
            var user = users.findByEmail("user@esprit.tn").orElseThrow();
            assertEquals("ROLE_USER", user.getRole().name());
            assertTrue(encoder.matches("User@123456", user.getPassword()));
        }
    }
}
