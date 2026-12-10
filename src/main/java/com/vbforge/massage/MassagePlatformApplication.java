package com.vbforge.massage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MassagePlatformApplication {

    public static void main(String[] args) {
        SpringApplication.run(MassagePlatformApplication.class, args);
    }
}