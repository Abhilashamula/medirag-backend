
package com.medirag.backend.dto;

import java.util.List;

public record SemanticTableResponse(

        Long documentId,
        String fileName,
        int pageNumber,
        int totalTables,
        int keyValueTables,
        int headerBasedTables,
        int unknownTables,
        long processingTimeMs,
        String extractionMethod,
        List<SemanticTable> tables,
        List<String> warnings

) {
}
