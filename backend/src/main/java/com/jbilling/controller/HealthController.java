package com.jbilling.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Health check for hosting platforms (Render: Health Check Path = /api/public/health). */
@RestController
public class HealthController {

    @GetMapping("/api/public/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
