package com.distribumind.shared.integration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class AiServiceClient {
    private static final Logger log = LoggerFactory.getLogger(AiServiceClient.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final String baseUrl;
    private final String serviceToken;

    @Autowired
    public AiServiceClient(RestTemplate restTemplate,
                           @Value("${ai.service.base-url:http://localhost:8000}") String baseUrl,
                           @Value("${ai.service.token:}") String serviceToken) {
        this.restTemplate = restTemplate;
        this.baseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
        this.serviceToken = serviceToken == null ? "" : serviceToken.trim();
    }

    public AiServiceClient(RestTemplate restTemplate, String baseUrl) {
        this(restTemplate, baseUrl, "");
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

    public Optional<AiExplanationResponse> assistant(Object businessData) {
        String language = businessData instanceof Map<?, ?> data && "ar".equals(data.get("response_language")) ? "ar" : "en";
        return request("/ai/assistant", businessData, language);
    }

    public Optional<AiExplanationResponse> kpiResult(Object businessData) {
        return request("/ai/summarize-kpis", businessData, "en");
    }

    public Optional<AiExplanationResponse> demandResult(Object businessData) {
        return request("/ai/demand-insights", businessData, "en");
    }

    public Optional<AiExplanationResponse> scenarioResult(Object businessData, String language) {
        return request("/ai/explain-scenario", businessData, language);
    }

    public Optional<JsonNode> forecast(Object numericalSeries) {
        try {
            return Optional.ofNullable(restTemplate.postForObject(baseUrl + "/ai/forecast",
                    new HttpEntity<>(objectMapper.writeValueAsString(numericalSeries), headers()), JsonNode.class));
        } catch (RestClientException | JsonProcessingException error) {
            log.warn("Forecast service request failed: {}", error.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private Optional<String> post(String path, Object businessData, String responseLanguage) {
        return request(path, businessData, responseLanguage).map(AiExplanationResponse::explanation);
    }

    private Optional<AiExplanationResponse> request(String path, Object businessData, String responseLanguage) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("response_language",
                responseLanguage == null || responseLanguage.isBlank() ? "en" : responseLanguage);
        request.put("business_data", businessData);

        try {
            String json = objectMapper.writeValueAsString(request);
            AiExplanationResponse response = restTemplate.postForObject(
                    baseUrl + path,
                    new HttpEntity<>(json, headers()),
                    AiExplanationResponse.class
            );
            if (response == null || response.explanation() == null
                    || response.explanation().isBlank()) {
                log.warn("AI service {} returned an empty explanation", path);
                return Optional.empty();
            }
            return Optional.of(response);
        } catch (HttpStatusCodeException e) {
            log.warn("AI service {} rejected a request with HTTP {}", path, e.getStatusCode().value());
            return Optional.empty();
        } catch (JsonProcessingException e) {
            log.warn("AI service {} request could not be serialized", path);
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("AI service {} is unavailable: {}", path, e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (!serviceToken.isBlank()) headers.setBearerAuth(serviceToken);
        return headers;
    }

    public record AiExplanationResponse(String explanation, boolean simulated, String source) {
        public AiExplanationResponse {
            source = "local".equals(source) || "claude".equals(source) || "simulated".equals(source)
                    ? source : simulated ? "simulated" : "unknown";
        }

        public AiExplanationResponse(String explanation, boolean simulated) { this(explanation, simulated, null); }
        public AiExplanationResponse(String explanation) { this(explanation, false, null); }
    }
}
