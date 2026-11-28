
package com.medirag.backend.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.medirag.backend.dto.GridCellOcrResult;
import com.medirag.backend.dto.GridTableOcrResult;
import com.medirag.backend.dto.SemanticField;
import com.medirag.backend.dto.SemanticRow;
import com.medirag.backend.dto.SemanticTable;

@Service
public class SemanticTableService {

    @Value("${medirag.semantic.low-confidence-threshold:70}")
    private double lowConfidenceThreshold;

    private static final String KEY_VALUE = "KEY_VALUE";

    private static final String HEADER_BASED = "HEADER_BASED";

    private static final String UNKNOWN = "UNKNOWN";

    private static final Set<String> HEADER_TERMS = Set.of(

            "sl",
            "sl no",
            "s no",
            "serial no",
            "name",
            "test",
            "test name",
            "investigation",
            "parameter",
            "result",
            "value",
            "unit",
            "units",
            "reference",
            "reference value",
            "reference range",
            "normal range",
            "method",
            "drug",
            "drug dosage",
            "drug and dosage",
            "medication",
            "dose",
            "dosage",
            "frequency",
            "duration",
            "route",
            "fluid",
            "volume",
            "notes",
            "remarks",
            "description",
            "item",
            "quantity",
            "price",
            "amount",
            "date",
            "status",
            "code",
            "day",
            "d1",
            "d2",
            "d3",
            "d4",
            "d5"
    );

    private static final Set<String> FIELD_TERMS = Set.of(

            "name",
            "patient name",
            "patient id",
            "id",
            "uhid",
            "age",
            "sex",
            "gender",
            "ht",
            "wt",
            "height",
            "weight",
            "bsa",
            "bmi",
            "diagnosis",
            "protocol",
            "freq",
            "frequency",
            "type",
            "status",
            "address",
            "department",
            "hospital",
            "doctor",
            "date",
            "registration no",
            "contact",
            "phone",
            "email",
            "dob",
            "blood group",
            "employee id",
            "employee name",
            "customer name",
            "customer id",
            "invoice no",
            "invoice date",
            "reference no"
    );

    public List<SemanticTable> analyzeTables(
            List<GridTableOcrResult> tables) {

        List<SemanticTable> results = new ArrayList<>();

        if (tables == null) {
            return results;
        }

        for (GridTableOcrResult table : tables) {

            results.add(analyzeTable(table));
        }

        return List.copyOf(results);
    }

    public SemanticTable analyzeTable(
            GridTableOcrResult table) {

        List<List<GridCellOcrResult>> rows = table.rows();

        if (rows == null || rows.isEmpty()) {

            return createUnknownTable(
                    table,
                    "Table contains no rows"
            );
        }

        if (isKeyValueTable(rows, table.totalColumns())) {

            return buildKeyValueTable(table);
        }

        if (isHeaderBasedTable(rows, table.totalColumns())) {

            return buildHeaderBasedTable(table);
        }

        return createUnknownTable(
                table,
                "Unable to confidently determine table semantics"
        );
    }

    private boolean isKeyValueTable(
            List<List<GridCellOcrResult>> rows,
            int columns) {

        if (columns < 2 || columns % 2 != 0) {

            return false;
        }

        int recognizedLabels = 0;
        int possibleLabels = 0;
        int rowsWithLabels = 0;

        for (List<GridCellOcrResult> row : rows) {

            if (row == null || row.size() != columns) {

                return false;
            }

            boolean rowHasLabel = false;

            for (int column = 0;
                    column < columns;
                    column += 2) {

                possibleLabels++;

                GridCellOcrResult cell = row.get(column);

                String label = normalize(cell.text());

                if (FIELD_TERMS.contains(label)
                        && isReliableLabel(cell)) {

                    recognizedLabels++;
                    rowHasLabel = true;
                }
            }

            if (rowHasLabel) {
                rowsWithLabels++;
            }
        }

        if (possibleLabels == 0) {
            return false;
        }

        double ratio =
                (double) recognizedLabels / possibleLabels;

        return recognizedLabels >= 2
                && ratio >= 0.75
                && rowsWithLabels == rows.size();
    }

    private boolean isHeaderBasedTable(
            List<List<GridCellOcrResult>> rows,
            int columns) {

        if (rows.size() < 2 || columns < 2) {

            return false;
        }

        List<GridCellOcrResult> firstRow = rows.get(0);

        if (firstRow == null
                || firstRow.size() != columns) {

            return false;
        }

        int recognizedHeaders = 0;

        Set<String> uniqueHeaders = new HashSet<>();

        for (GridCellOcrResult cell : firstRow) {

            String text = normalize(cell.text());

            if (text.isBlank()
                    || !isReliableLabel(cell)
                    || !uniqueHeaders.add(text)) {

                return false;
            }

            if (HEADER_TERMS.contains(text)) {

                recognizedHeaders++;
            }
        }

        double ratio =
                (double) recognizedHeaders / columns;

        return recognizedHeaders >= 2
                && ratio >= 0.60;
    }

    private boolean isReliableLabel(
            GridCellOcrResult cell) {

        return cell != null
                && "EXTRACTED".equals(
                        String.valueOf(cell.status())
                )
                && cell.confidence() != null
                && Double.isFinite(cell.confidence())
                && cell.confidence() >= lowConfidenceThreshold;
    }

    private SemanticTable buildKeyValueTable(
            GridTableOcrResult table) {

        List<SemanticRow> records = new ArrayList<>();

        for (int rowIndex = 0;
                rowIndex < table.rows().size();
                rowIndex++) {

            List<GridCellOcrResult> row =
                    table.rows().get(rowIndex);

            List<SemanticField> fields = new ArrayList<>();

            for (int column = 0;
                    column + 1 < row.size();
                    column += 2) {

                GridCellOcrResult labelCell =
                        row.get(column);

                GridCellOcrResult valueCell =
                        row.get(column + 1);

                String label = safeText(labelCell.text());

                List<String> warnings = new ArrayList<>();

                if (!isReliableLabel(labelCell)
                        || !FIELD_TERMS.contains(
                                normalize(label))) {

                    warnings.add(
                            "Field label requires verification"
                    );
                }

                if (label.isBlank()) {

                    label = "Column " + (column + 1);

                    warnings.add(
                            "Original field label is missing"
                    );
                }

                fields.add(
                        createField(
                                label,
                                valueCell,
                                rowIndex,
                                column + 1,
                                warnings
                        )
                );
            }

            records.add(
                    new SemanticRow(
                            rowIndex,
                            List.copyOf(fields),
                            true,
                            List.of(
                                    "Key-value relationships are inferred"
                            )
                    )
            );
        }

        return new SemanticTable(

                table.tableIndex(),
                table.pageNumber(),
                KEY_VALUE,
                "Recognized alternating label and value columns",
                table.totalRows(),
                table.totalColumns(),
                List.of(),
                List.copyOf(records),
                table.averageConfidence(),
                true,
                table.rows(),
                tableWarnings(table)
        );
    }

    private SemanticTable buildHeaderBasedTable(
            GridTableOcrResult table) {

        List<String> headers = new ArrayList<>();

        List<GridCellOcrResult> headerRow =
                table.rows().get(0);

        for (GridCellOcrResult cell : headerRow) {

            headers.add(safeText(cell.text()));
        }

        List<SemanticRow> records = new ArrayList<>();

        for (int rowIndex = 1;
                rowIndex < table.rows().size();
                rowIndex++) {

            List<GridCellOcrResult> row =
                    table.rows().get(rowIndex);

            List<SemanticField> fields = new ArrayList<>();

            List<String> rowWarnings = new ArrayList<>();

            if (row.size() != headers.size()) {

                rowWarnings.add(
                        "Row and header column counts differ"
                );
            }

            for (int column = 0;
                    column < row.size();
                    column++) {

                String label = column < headers.size()
                        ? headers.get(column)
                        : "Column " + (column + 1);

                fields.add(
                        createField(
                                label,
                                row.get(column),
                                rowIndex,
                                column,
                                List.of()
                        )
                );
            }

            records.add(
                    new SemanticRow(
                            rowIndex,
                            List.copyOf(fields),
                            true,
                            List.copyOf(rowWarnings)
                    )
            );
        }

        return new SemanticTable(

                table.tableIndex(),
                table.pageNumber(),
                HEADER_BASED,
                "Recognized first-row column headers",
                table.totalRows(),
                table.totalColumns(),
                List.copyOf(headers),
                List.copyOf(records),
                table.averageConfidence(),
                true,
                table.rows(),
                tableWarnings(table)
        );
    }

    private SemanticField createField(
            String label,
            GridCellOcrResult cell,
            int rowIndex,
            int columnIndex,
            List<String> additionalWarnings) {

        List<String> warnings =
                new ArrayList<>(additionalWarnings);

        if (cell.warnings() != null) {

            warnings.addAll(cell.warnings());
        }

        String status = String.valueOf(cell.status());

        String rawText = safeText(cell.text());

        String value = null;

        if ("EXTRACTED".equals(status)
                && !rawText.isBlank()) {

            value = rawText;

        } else {

            warnings.add(
                    "No reliable extracted value; do not infer"
            );
        }

        Double confidence = cell.confidence();

        if (confidence != null
                && (!Double.isFinite(confidence)
                || confidence < lowConfidenceThreshold)) {

            warnings.add(
                    "Low or invalid OCR confidence"
            );
        }

        if (rawText.contains("?")
                || rawText.contains("\uFFFD")) {

            warnings.add(
                    "Ambiguous OCR characters detected"
            );
        }

        return new SemanticField(

                label,
                value,
                rowIndex,
                columnIndex,
                confidence,
                status,
                true,
                warnings.stream().distinct().toList()
        );
    }

    private SemanticTable createUnknownTable(
            GridTableOcrResult table,
            String reason) {

        List<String> warnings =
                new ArrayList<>(tableWarnings(table));

        warnings.add(reason);

        warnings.add(
                "Do not infer relationships from this table"
        );

        return new SemanticTable(

                table.tableIndex(),
                table.pageNumber(),
                UNKNOWN,
                reason,
                table.totalRows(),
                table.totalColumns(),
                List.of(),
                List.of(),
                table.averageConfidence(),
                true,
                table.rows() == null
                        ? List.of()
                        : table.rows(),
                List.copyOf(warnings)
        );
    }

    private List<String> tableWarnings(
            GridTableOcrResult table) {

        List<String> warnings = new ArrayList<>();

        if (table.warnings() != null) {

            warnings.addAll(table.warnings());
        }

        warnings.add(
                "Table classification is heuristic"
        );

        warnings.add(
                "Medical values are not clinically verified"
        );

        return warnings.stream().distinct().toList();
    }

    private String normalize(String value) {

        return safeText(value)
                .toLowerCase(Locale.ROOT)
                .replace("&", " and ")
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private String safeText(String value) {

        return value == null ? "" : value.trim();
    }
}
