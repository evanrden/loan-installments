package io.github.evanrden.loans;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base class for tests that need the database. Starts a real PostgreSQL once for the whole
 * test run (the server binaries come from a Maven dependency, so nothing has to be installed
 * and Docker isn't needed), then points Spring at it.
 *
 * It also swaps the app's clock for {@link TestClock}, so a test can say "today is 10 March".
 */
@Import(TestDatabase.MovableClock.class)
public abstract class TestDatabase {

    private static final EmbeddedPostgres POSTGRES = start();

    protected static final TestClock CLOCK = new TestClock();

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException("could not start the test PostgreSQL", e);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    /**
     * Every test starts on 1 January 2027 unless it sets its own date. Tests used to run on the
     * real date, so loans due in February 2027 would have turned OVERDUE (and failed the tests)
     * once that date really came.
     */
    public static final LocalDate DEFAULT_TODAY = LocalDate.of(2027, 1, 1);

    @BeforeEach
    void startOnTheDefaultDay() {
        CLOCK.setToday(DEFAULT_TODAY);
    }

    @AfterEach
    void resetTheClock() {
        CLOCK.setToday(DEFAULT_TODAY);
    }

    @TestConfiguration
    static class MovableClock {

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
