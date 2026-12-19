package com.distribumind.modules.optimization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectReader;
import com.fasterxml.jackson.databind.json.JsonMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

import static com.distribumind.modules.optimization.OptimizationModel.*;

@RestController
@RequestMapping("/api/v1/optimization")
public class OptimizationController {
    private static final int MAX_BODY_BYTES = 256 * 1024;
    private static final ObjectReader READER = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build().readerFor(Scenario.class);

    private final OptimizationService service;

    public OptimizationController(OptimizationService service) {
        this.service = service;
    }

    @PostMapping(value = "/solve", consumes = "application/json")
    @PreAuthorize("hasAnyRole('MANAGER','ADMIN','SUPER_ADMIN')")
    public ResponseEntity<Result> solve(HttpServletRequest request) throws IOException {
        byte[] body = request.getInputStream().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            return ResponseEntity.status(413).body(Result.status(Status.INVALID_INPUT, "Request exceeds 256 KiB."));
        }
        try {
            Scenario scenario = READER.readValue(body);
            Result result = service.solve(scenario);
            if (result.status() == Status.BUSY) return ResponseEntity.status(429).body(result);
            if (result.status() == Status.INVALID_INPUT) return ResponseEntity.badRequest().body(result);
            return ResponseEntity.ok(result);
        } catch (JsonProcessingException exception) {
            return ResponseEntity.badRequest().body(Result.status(Status.INVALID_INPUT,
                    "Invalid scenario JSON. Check field names, types and numeric values."));
        }
    }
}
