package com.distribumind.shared.integration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Component
public class AiServiceClient {
    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public AiServiceClient(RestTemplate restTemplate,
                           @Value("${ai.service.base-url:http://localhost:8000}") String baseUrl) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
    }

    public Optional<String> explainScenario(Object businessData, String responseLanguage) {
        return post("/ai/explain-scenario", businessData, responseLanguage);
    }

    public Optional<String> summarizeKpis(Object businessData, String responseLanguage) {
        return post("/ai/summarize-kpis", businessData, responseLanguage);
    }

    public Optional<String> demandInsights(Object businessData, String responseLanguage) {
        return post("/ai/demand-insights", businessData, responseLanguage);
    }

    private Optional<String> post(String path, Object businessData, String responseLanguage) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("response_language",
                responseLanguage == null || responseLanguage.isBlank() ? "en" : responseLanguage);
        request.put("business_data", businessData);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        try {
            AiExplanationResponse response = restTemplate.postForObject(
                    baseUrl + path,
                    new HttpEntity<>(request, headers),
                    AiExplanationResponse.class
            );
            if (response == null || response.explanation() == null
                    || response.explanation().isBlank()) {
                log.warn("AI service {} returned an empty explanation", path);
                return Optional.empty();
            }
            return Optional.of(response.explanation());
        } catch (RestClientException e) {
            log.warn("AI service {} is unavailable: {}", path, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    public record AiExplanationResponse(String explanation) {}
}
