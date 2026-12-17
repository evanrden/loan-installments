package io.github.evanrden.loans;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class LoanInstallmentsApplicationTests extends TestDatabase {

    @Test
    void startsAndRunsTheMigrations() {
        // Fails if the app can't start, a Flyway migration breaks, or an entity
        // doesn't match its table (ddl-auto=validate).
    }
}
