
package com.medirag.backend.service;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;

import com.medirag.backend.entity.DocumentChunk;
import com.medirag.backend.repository.DocumentChunkRepository;

import org.springframework.stereotype.Service;

@Service
public class DocumentEmbeddingService {

    private final DocumentChunkRepository chunkRepository;
    private final OllamaEmbeddingService embeddingService;
    private final VectorStoreService vectorStoreService;

    @Value("${medirag.embedding.batch-size:16}")
    private int batchSize;

    public DocumentEmbeddingService(
            DocumentChunkRepository chunkRepository,
            OllamaEmbeddingService embeddingService,
            VectorStoreService vectorStoreService) {

        this.chunkRepository = chunkRepository;
        this.embeddingService = embeddingService;
        this.vectorStoreService = vectorStoreService;
    }

    public int generateEmbeddings(Long documentId) {

        List<DocumentChunk> chunks =
                chunkRepository.findByDocumentIdOrderByChunkIndexAsc(
                        documentId);

        if (chunks.isEmpty()) {
            throw new IllegalStateException(
                    "No chunks found for document ID: "
                    + documentId
                    + ". Index the document first.");
        }

        int completed = 0;
        int safeBatchSize = Math.max(1, batchSize);
        for (int start = 0; start < chunks.size(); start += safeBatchSize) {
            List<DocumentChunk> batch = chunks.subList(start,
                    Math.min(start + safeBatchSize, chunks.size()));
            List<float[]> embeddings = embeddingService.embedBatch(
                    batch.stream().map(DocumentChunk::getContent).toList());
            for (int i = 0; i < batch.size(); i++) {
                vectorStoreService.saveEmbedding(batch.get(i).getId(), embeddings.get(i));
                completed++;
            }
        }

        return completed;
    }
}
