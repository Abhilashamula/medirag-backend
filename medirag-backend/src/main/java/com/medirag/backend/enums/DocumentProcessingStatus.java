
package com.medirag.backend.enums;

public enum DocumentProcessingStatus {
    QUEUED,
    EXTRACTING,
    OCR_PROCESSING,
    STRUCTURING,
    INDEXING,
    EMBEDDING,
    READY,
    FAILED,
    CANCELLED
}
