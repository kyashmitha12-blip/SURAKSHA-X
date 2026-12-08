package com.surakshax.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SurakshaBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(SurakshaBackendApplication.class, args);
    }
}
