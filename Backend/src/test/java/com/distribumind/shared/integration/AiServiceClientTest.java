package com.distribumind.shared.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class AiServiceClientTest {
    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private AiServiceClient client;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new AiServiceClient(restTemplate, "http://ai-service:8000");
    }

    @Test
    void sendsCommonEnvelopeAndReturnsExplanation() {
        server.expect(requestTo("http://ai-service:8000/ai/demand-insights"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "response_language": "ar",
                          "business_data": {"rows": []}
                        }
                        """))
                .andRespond(withSuccess("{\"explanation\":\"AI explanation\"}",
                        MediaType.APPLICATION_JSON));

        Optional<String> result = client.demandInsights(Map.of("rows", java.util.List.of()), "ar");

        assertTrue(result.isPresent());
        assertEquals("AI explanation", result.orElseThrow());
        server.verify();
    }

    @Test
    void returnsEmptyWhenServiceFails() {
        server.expect(requestTo("http://ai-service:8000/ai/summarize-kpis"))
                .andRespond(withServiceUnavailable());

        Optional<String> result = client.summarizeKpis(Map.of("kpis", java.util.List.of()), "en");

        assertTrue(result.isEmpty());
        server.verify();
    }
}
