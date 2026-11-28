
package com.medirag.backend.dto;

import java.util.List;

public record SemanticTable(

        int tableIndex,
        int pageNumber,
        String tableType,
        String classificationReason,
        int totalRows,
        int totalColumns,
        List<String> headers,
        List<SemanticRow> records,
        Double averageConfidence,
        boolean requiresVerification,
        List<List<GridCellOcrResult>> originalRows,
        List<String> warnings

) {
}
