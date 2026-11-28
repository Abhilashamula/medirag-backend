package com.medirag.backend;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.medirag.backend.service.VectorStoreService;

class VectorStoreServiceTests {

    private final VectorStoreService service =
            new VectorStoreService(new JdbcTemplate());

    @Test
    void rejectsEmbeddingWithWrongDimension() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.toVectorString(new float[767])
        );
    }

    @Test
    void produces768DimensionVectorString() {
        float[] vector = new float[768];
        String encoded = service.toVectorString(vector);
        assertTrue(encoded.startsWith("["));
        assertTrue(encoded.endsWith("]"));
        assertTrue(encoded.contains(","));
    }
}
