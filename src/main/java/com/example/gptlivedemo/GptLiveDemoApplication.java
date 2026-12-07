package com.example.gptlivedemo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class GptLiveDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(GptLiveDemoApplication.class, args);
    }

}
