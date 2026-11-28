package com.medirag.backend.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.medirag.backend.service.OllamaService;

@RestController
@RequestMapping("/api/health")
public class SystemHealthController {

    private final OllamaService ollamaService;
    private final JdbcTemplate jdbcTemplate;

    public SystemHealthController(
            OllamaService ollamaService,
            JdbcTemplate jdbcTemplate) {
        this.ollamaService = ollamaService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> health() {
        boolean databaseAvailable = true;
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
        } catch (RuntimeException exception) {
            databaseAvailable = false;
        }

        return ResponseEntity.ok(Map.of(
                "database", databaseAvailable ? "UP" : "DOWN",
                "ollama", ollamaService.isAvailable() ? "UP" : "DOWN",
                "status", databaseAvailable && ollamaService.isAvailable()
                        ? "UP"
                        : "DEGRADED"
        ));
    }
}
