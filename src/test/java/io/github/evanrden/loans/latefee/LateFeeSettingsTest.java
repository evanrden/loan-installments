package io.github.evanrden.loans.latefee;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;

/**
 * A missing late fee setting used to go unnoticed until the first overdue payment crashed.
 * Now the app refuses to start.
 */
class LateFeeSettingsTest {

    @EnableConfigurationProperties(LateFeePolicy.class)
    static class Settings {
    }

    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(Settings.class);

    @Test
    void startsWithBothSettings() {
        app.withPropertyValues("loans.late-fee.daily-percent=0.1", "loans.late-fee.cap-percent=10")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void refusesToStartWithoutThem() {
        app.run(context -> assertThat(context).hasFailed());
        app.withPropertyValues("loans.late-fee.daily-percent=0.1")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void refusesNonsenseValues() {
        app.withPropertyValues("loans.late-fee.daily-percent=-1", "loans.late-fee.cap-percent=10")
                .run(context -> assertThat(context).hasFailed());
        app.withPropertyValues("loans.late-fee.daily-percent=0.1", "loans.late-fee.cap-percent=500")
                .run(context -> assertThat(context).hasFailed());
    }
}
