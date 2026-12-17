package io.github.evanrden.loans;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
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

    @AfterEach
    void backToRealTime() {
        CLOCK.useRealTime();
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
