package io.github.evanrden.loans;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The app asks this clock for "now" instead of calling Instant.now() directly, so tests can
 * replace it with a fixed date (needed for late fees in the next step).
 */
@Configuration
public class ClockConfig {

    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Jakarta"));
    }
}
