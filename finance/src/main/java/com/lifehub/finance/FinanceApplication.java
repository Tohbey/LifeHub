package com.lifehub.finance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FinanceApplication {

    /** Starts the finance service. */
    public static void main(String[] args) {
        SpringApplication.run(FinanceApplication.class, args);
    }
}
