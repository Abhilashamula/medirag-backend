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
                        : "DEGRADED",
                "databaseDetails", databaseDetails(databaseAvailable)
        ));
    }

    private Map<String, Object> databaseDetails(boolean databaseAvailable) {
        if (!databaseAvailable) {
            return Map.of("available", false);
        }

        String vectorVersion = "UNKNOWN";
        try {
            vectorVersion = jdbcTemplate.queryForObject(
                    "SELECT extversion FROM pg_extension WHERE extname = 'vector'",
                    String.class
            );
        } catch (RuntimeException exception) {
            vectorVersion = "NOT_INSTALLED";
        }

        String embeddingType = "UNKNOWN";
        try {
            embeddingType = jdbcTemplate.queryForObject("""
                    SELECT format_type(a.atttypid, a.atttypmod)
                    FROM pg_attribute a
                    JOIN pg_class c ON c.oid = a.attrelid
                    JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE n.nspname = 'public'
                      AND c.relname = 'document_chunks'
                      AND a.attname = 'embedding'
                    """, String.class);
        } catch (RuntimeException exception) {
            embeddingType = "NOT_FOUND";
        }

        Integer documentCount = 0;
        Integer chunkCount = 0;
        try {
            documentCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM documents", Integer.class);
            chunkCount = jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM document_chunks", Integer.class);
        } catch (RuntimeException exception) {
            // Counts remain zero when the schema is not initialized.
        }

        return Map.of(
                "available", true,
                "pgvectorVersion", vectorVersion,
                "embeddingColumn", embeddingType,
                "documentCount", documentCount,
                "chunkCount", chunkCount
        );
    }
}
