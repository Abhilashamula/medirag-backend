
package com.medirag.backend.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.medirag.backend.dto.GridOcrResponse;
import com.medirag.backend.dto.SemanticTable;
import com.medirag.backend.dto.SemanticTableResponse;
import com.medirag.backend.service.SemanticTableService;

@RestController
@RequestMapping("/api/tables")
@CrossOrigin(origins = {

        "http://localhost:5173",
        "http://localhost:5174",
        "http://localhost:5175"
})
public class SemanticTableController {

    private final GridTableOcrController gridOcrController;

    private final SemanticTableService semanticTableService;

    public SemanticTableController(

            GridTableOcrController gridOcrController,

            SemanticTableService semanticTableService) {

        this.gridOcrController = gridOcrController;

        this.semanticTableService = semanticTableService;
    }

    @GetMapping("/semantic/{documentId}")
    public ResponseEntity<SemanticTableResponse> extract(

            @PathVariable Long documentId,

            @RequestParam(defaultValue = "1") int page

    ) throws IOException {

        long startTime = System.nanoTime();

        GridOcrResponse ocrResponse =
                gridOcrController.extract(
                        documentId,
                        page
                ).getBody();

        if (ocrResponse == null) {

            throw new ResponseStatusException(

                    HttpStatus.INTERNAL_SERVER_ERROR,

                    "Grid OCR returned no response"
            );
        }

        List<SemanticTable> tables =
                semanticTableService.analyzeTables(
                        ocrResponse.tables()
                );

        int keyValueTables = 0;

        int headerBasedTables = 0;

        int unknownTables = 0;

        for (SemanticTable table : tables) {

            switch (table.tableType()) {

                case "KEY_VALUE" ->
                        keyValueTables++;

                case "HEADER_BASED" ->
                        headerBasedTables++;

                default ->
                        unknownTables++;
            }
        }

        long processingTime =
                (System.nanoTime() - startTime)
                / 1_000_000;

        List<String> warnings = new ArrayList<>();

        if (ocrResponse.warnings() != null) {

            warnings.addAll(ocrResponse.warnings());
        }

        warnings.add(
                "Semantic relationships require verification"
        );

        warnings.add(
                "Missing values are not automatically inferred"
        );

        warnings.add(
                "Semantic results are not yet indexed into RAG"
        );

        return ResponseEntity.ok(

                new SemanticTableResponse(

                        documentId,

                        ocrResponse.fileName(),

                        page,

                        tables.size(),

                        keyValueTables,

                        headerBasedTables,

                        unknownTables,

                        processingTime,

                        "OPENCV_TESSERACT_SEMANTIC_ANALYSIS",

                        tables,

                        warnings.stream()
                                .distinct()
                                .toList()
                )
        );
    }
}
