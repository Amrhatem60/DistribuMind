package com.distribumind;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DistribuMindApplication {
    public static void main(String[] args) {
        SpringApplication.run(DistribuMindApplication.class, args);
    }
}
