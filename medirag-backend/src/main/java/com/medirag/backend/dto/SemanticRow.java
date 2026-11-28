
package com.medirag.backend.dto;

import java.util.List;

public record SemanticRow(

        int rowIndex,
        List<SemanticField> fields,
        boolean requiresVerification,
        List<String> warnings

) {
}
