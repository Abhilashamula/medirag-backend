
package com.medirag.backend.service;

import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.LinkedHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class OllamaEmbeddingService {

    private static final int DIMENSIONS = 768;

    private final RestClient restClient;
    private final String model;
    private final Map<String, float[]> queryCache = new LinkedHashMap<>(128, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
            return size() > 256;
        }
    };

    public OllamaEmbeddingService(
            @Value("${medirag.ollama.base-url:http://localhost:11434}")
            String baseUrl,
            @Value("${medirag.ollama.embedding-model:nomic-embed-text}")
            String model) {

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();

        this.model = model;
    }

    public record EmbedResponse(
            List<List<Double>> embeddings
    ) {}

    public float[] embed(String text) {

        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException(
                    "Embedding text cannot be empty");
        }

        String cacheKey = text.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
        synchronized (queryCache) {
            float[] cached = queryCache.get(cacheKey);
            if (cached != null) return cached.clone();
        }
        Map<String, Object> request = Map.of(
                "model", model,
                "input", text
        );

        EmbedResponse response;
        try {
            response = restClient.post()
                    .uri("/api/embed")
                    .body(request)
                    .retrieve()
                    .body(EmbedResponse.class);
        } catch (RestClientException exception) {
            throw new IllegalStateException("Ollama embedding request failed", exception);
        }

        if (response == null
                || response.embeddings() == null
                || response.embeddings().isEmpty()) {

            throw new IllegalStateException(
                    "Ollama returned no embeddings");
        }

        List<Double> values =
                response.embeddings().get(0);

        if (values == null
                || values.size() != DIMENSIONS) {

            throw new IllegalStateException(
                    "Expected 768 embedding dimensions");
        }

        float[] vector = new float[DIMENSIONS];

        for (int i = 0; i < DIMENSIONS; i++) {

            Double value = values.get(i);

            if (value == null || !Double.isFinite(value)) {
                throw new IllegalStateException(
                        "Invalid embedding value at " + i);
            }

            vector[i] = value.floatValue();
        }

        synchronized (queryCache) { queryCache.put(cacheKey, vector.clone()); }
        return vector;
    }

    /** Embeds multiple chunks in one Ollama request. This is substantially
     * faster than making one HTTP request per chunk during ingestion. */
    public List<float[]> embedBatch(List<String> texts) {
        if (texts == null || texts.isEmpty()) return List.of();
        if (texts.stream().anyMatch(text -> text == null || text.isBlank())) {
            throw new IllegalArgumentException("Embedding text cannot be empty");
        }

        Map<String, Object> request = Map.of("model", model, "input", texts);
        EmbedResponse response;
        try {
            response = restClient.post()
                    .uri("/api/embed")
                    .body(request)
                    .retrieve()
                    .body(EmbedResponse.class);
        } catch (RestClientException exception) {
            // Older Ollama releases accept only one input at a time.
            return texts.stream().map(this::embed).toList();
        }
        if (response == null || response.embeddings() == null
                || response.embeddings().size() != texts.size()) {
            return texts.stream().map(this::embed).toList();
        }

        List<float[]> result = new ArrayList<>(texts.size());
        for (List<Double> values : response.embeddings()) {
            if (values == null || values.size() != DIMENSIONS) {
                throw new IllegalStateException("Expected 768 embedding dimensions");
            }
            float[] vector = new float[DIMENSIONS];
            for (int i = 0; i < DIMENSIONS; i++) {
                Double value = values.get(i);
                if (value == null || !Double.isFinite(value)) {
                    throw new IllegalStateException("Invalid embedding value at " + i);
                }
                vector[i] = value.floatValue();
            }
            result.add(vector);
        }
        return result;
    }
}
