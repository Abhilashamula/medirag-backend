
package com.medirag.backend.dto;

import java.util.List;

public record SemanticField(

        String label,
        String value,
        int rowIndex,
        int columnIndex,
        Double confidence,
        String status,
        boolean requiresVerification,
        List<String> warnings

) {
}
