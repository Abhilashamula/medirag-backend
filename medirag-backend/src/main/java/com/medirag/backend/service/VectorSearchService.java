
package com.medirag.backend.service;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

@Service
public class VectorSearchService {

    private final JdbcTemplate jdbcTemplate;
    private final OllamaEmbeddingService embeddingService;
    private final VectorStoreService vectorStoreService;

    public VectorSearchService(
            JdbcTemplate jdbcTemplate,
            OllamaEmbeddingService embeddingService,
            VectorStoreService vectorStoreService) {

        this.jdbcTemplate = jdbcTemplate;
        this.embeddingService = embeddingService;
        this.vectorStoreService = vectorStoreService;
    }

    @PostConstruct
    void ensureSearchIndexes() {
        // These are safe on PostgreSQL and make both retrieval paths scale.
        // Keep startup resilient for local/test databases without pgvector.
        try {
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_chunks_content_fts "
                    + "ON document_chunks USING GIN (to_tsvector('english', coalesce(content, '')))");
        } catch (Exception ignored) { }
        try {
            jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_chunks_embedding_hnsw "
                    + "ON document_chunks USING hnsw (embedding vector_cosine_ops)");
        } catch (Exception ignored) { }
    }

    public record VectorSearchResult(
            Long documentId,
            String fileName,
            Integer chunkIndex,
            Integer pageNumber,
            String content,
            Double similarity
    ) {}

    public List<VectorSearchResult> search(
            String question,
            int limit) {

        float[] questionEmbedding =
                embeddingService.embed(question);

        String vector =
                vectorStoreService.toVectorString(
                        questionEmbedding);

        String sql = """
            SELECT
                c.document_id,
                d.file_name,
                c.chunk_index,
                c.page_number,
                c.content,
                1 - (
                    c.embedding <=> CAST(? AS vector)
                ) AS similarity
            FROM document_chunks c
            JOIN documents d
                ON d.id = c.document_id
           WHERE c.embedding IS NOT NULL
        		AND d.processing_status = 'READY'
            ORDER BY
                c.embedding <=> CAST(? AS vector)
            LIMIT ?
            """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new VectorSearchResult(
                        rs.getLong("document_id"),
                        rs.getString("file_name"),
                        rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                vector,
                vector,
                limit
        );
    }

    public List<VectorSearchResult> search(
            String question,
            int limit,
            List<Long> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return search(question, limit);
        }

        List<Long> validIds = documentIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        if (validIds.isEmpty()) {
            return List.of();
        }

        String placeholders = validIds.stream()
                .map(id -> "?")
                .reduce((left, right) -> left + "," + right)
                .orElse("?");

        float[] questionEmbedding = embeddingService.embed(question);
        String vector = vectorStoreService.toVectorString(questionEmbedding);
        String sql = """
            SELECT c.document_id, d.file_name, c.chunk_index, c.page_number,
                   c.content, 1 - (c.embedding <=> CAST(? AS vector)) AS similarity
            FROM document_chunks c
            JOIN documents d ON d.id = c.document_id
            WHERE c.embedding IS NOT NULL
              AND d.processing_status = 'READY'
              AND c.document_id IN (%s)
            ORDER BY c.embedding <=> CAST(? AS vector)
            LIMIT ?
            """.formatted(placeholders);

        Object[] arguments = new Object[validIds.size() + 3];
        arguments[0] = vector;
        arguments[arguments.length - 2] = vector;
        arguments[arguments.length - 1] = limit;
        for (int i = 0; i < validIds.size(); i++) {
            arguments[i + 1] = validIds.get(i);
        }

        return jdbcTemplate.query(sql, (rs, rowNum) ->
                new VectorSearchResult(
                        rs.getLong("document_id"),
                        rs.getString("file_name"),
                        rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                arguments
        );
    }

    public List<VectorSearchResult> keywordSearch(
            String question,
            int limit) {
        if (question == null || question.isBlank()) {
            return List.of();
        }

        String sql = """
            SELECT
                c.document_id,
                d.file_name,
                c.chunk_index,
                c.page_number,
                c.content,
                ts_rank(to_tsvector('english', coalesce(c.content, '')),
                        plainto_tsquery('english', ?)) AS similarity
            FROM document_chunks c
            JOIN documents d ON d.id = c.document_id
            WHERE d.processing_status = 'READY'
              AND to_tsvector('english', coalesce(c.content, ''))
                  @@ plainto_tsquery('english', ?)
            ORDER BY similarity DESC
            LIMIT ?
            """;

        return jdbcTemplate.query(
                sql,
                (rs, rowNum) -> new VectorSearchResult(
                        rs.getLong("document_id"),
                        rs.getString("file_name"),
                        rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                question,
                question,
                limit
        );
    }

    public List<VectorSearchResult> keywordSearch(
            String question,
            int limit,
            List<Long> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            return keywordSearch(question, limit);
        }

        List<Long> validIds = documentIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
        if (validIds.isEmpty()) {
            return List.of();
        }

        String placeholders = validIds.stream()
                .map(id -> "?")
                .reduce((left, right) -> left + "," + right)
                .orElse("?");

        String sql = """
            SELECT c.document_id, d.file_name, c.chunk_index, c.page_number,
                   c.content,
                   ts_rank(to_tsvector('english', coalesce(c.content, '')),
                           plainto_tsquery('english', ?)) AS similarity
            FROM document_chunks c
            JOIN documents d ON d.id = c.document_id
            WHERE d.processing_status = 'READY'
              AND c.document_id IN (%s)
              AND to_tsvector('english', coalesce(c.content, ''))
                  @@ plainto_tsquery('english', ?)
            ORDER BY similarity DESC
            LIMIT ?
            """.formatted(placeholders);

        Object[] arguments = new Object[validIds.size() + 3];
        arguments[0] = question;
        for (int i = 0; i < validIds.size(); i++) {
            arguments[i + 1] = validIds.get(i);
        }
        arguments[validIds.size() + 1] = question;
        arguments[validIds.size() + 2] = limit;

        return jdbcTemplate.query(sql, (rs, rowNum) ->
                new VectorSearchResult(
                        rs.getLong("document_id"),
                        rs.getString("file_name"),
                        rs.getInt("chunk_index"),
                        (Integer) rs.getObject("page_number"),
                        rs.getString("content"),
                        rs.getDouble("similarity")
                ),
                arguments
        );
    }
}
