package com.school.app.business;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration(proxyBeanMethods = false)
public class BusinessConfig {

    /** Month borders and "today" for all money rules are India time, whatever the server's own zone is. */
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    @Bean(name = "businessClock")
    public Clock businessClock() {
        return Clock.system(ZONE);
    }
}
