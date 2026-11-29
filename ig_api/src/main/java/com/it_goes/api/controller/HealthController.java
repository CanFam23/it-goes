package com.it_goes.api.controller;

import com.it_goes.api.service.HealthService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
public class HealthController {
    private final Logger logger = LoggerFactory.getLogger(HealthController.class);
    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    /** Liveness: the process is up and serving requests. Does not touch the database. */
    @GetMapping("health")
    public Map<String, Object> health(){
        logger.info("Health endpoint called");
        return Map.of("status", "UP",
                "time", Instant.now().toString(),
                "message", "OK");
    }

    /** Readiness: the API can reach its database. 503 (no error details) when it cannot. */
    @GetMapping("health/ready")
    public ResponseEntity<Map<String, Object>> ready() {
        boolean up = healthService.databaseReachable();
        Map<String, Object> body = Map.of("status", up ? "UP" : "DOWN",
                "time", Instant.now().toString());
        return ResponseEntity.status(up ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }
}
