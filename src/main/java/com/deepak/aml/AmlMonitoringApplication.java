package com.deepak.aml;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AmlMonitoringApplication {

    public static void main(String[] args) {
        SpringApplication.run(AmlMonitoringApplication.class, args);
    }
}
