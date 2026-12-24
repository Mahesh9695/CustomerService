package com.example.customer.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class WebConfig {

    @Bean
    Clock applicationClock() {
        return Clock.systemUTC();
    }
}
