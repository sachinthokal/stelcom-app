package com.stelcom.recharge;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TelecomApplication {

    private static final Logger log = LoggerFactory.getLogger(TelecomApplication.class);

    public static void main(String[] args) {
        log.info("Starting Stelcom Telecom Application Engine...");
        SpringApplication.run(TelecomApplication.class, args);
        log.info("Stelcom Telecom Application Engine is up and running successfully.");
    }
}