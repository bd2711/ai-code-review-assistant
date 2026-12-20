package com.codereview.assistant;

import com.codereview.assistant.config.GeminiProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(GeminiProperties.class)
public class AiCodeReviewAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiCodeReviewAssistantApplication.class, args);
    }
}
