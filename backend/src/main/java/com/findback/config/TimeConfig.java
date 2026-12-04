package com.findback.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfig {

    /** A single injectable clock keeps time-dependent logic deterministic in tests. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
