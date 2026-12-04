package com.trackinv.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

/** Lightweight liveness check; schema validation and the initial database connection happen at startup. */
@RestController
public class HealthController {
    @GetMapping("/api/health")
    public Map<String,String> health() { return Map.of("status", "UP"); }
}
