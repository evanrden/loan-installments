package io.github.evanrden.loans;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan // picks up LateFeePolicy and fills it from application.properties
public class LoanInstallmentsApplication {

    public static void main(String[] args) {
        SpringApplication.run(LoanInstallmentsApplication.class, args);
    }
}
