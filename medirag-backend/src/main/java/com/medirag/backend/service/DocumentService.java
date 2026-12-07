
package com.medirag.backend.service;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.apache.tika.Tika;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.medirag.backend.entity.Document;
import com.medirag.backend.enums.DocumentProcessingStatus;
import com.medirag.backend.event.DocumentUploadedEvent;
import com.medirag.backend.repository.DocumentRepository;
import com.medirag.backend.repository.DocumentChunkRepository;

@Service
public class DocumentService {

    private static final long MAX_FILE_SIZE =
            250L * 1024 * 1024;

    private static final Map<String, Set<String>>
            SUPPORTED_FORMATS = Map.ofEntries(

        Map.entry(".pdf", Set.of(
            "application/pdf"
        )),

        Map.entry(".docx", Set.of(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )),

        Map.entry(".xlsx", Set.of(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )),

        Map.entry(".pptx", Set.of(
            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        )),

        Map.entry(".txt", Set.of(
            "text/plain"
        )),

        Map.entry(".csv", Set.of(
            "text/csv",
            "text/plain"
        )),

        Map.entry(".json", Set.of(
            "application/json",
            "text/plain"
        )),

        Map.entry(".html", Set.of(
            "text/html",
            "text/plain"
        )),

        Map.entry(".htm", Set.of(
            "text/html",
            "text/plain"
        )),

        Map.entry(".xml", Set.of(
            "application/xml",
            "text/xml",
            "text/plain"
        )),

        Map.entry(".png", Set.of(
            "image/png"
        )),

        Map.entry(".jpg", Set.of(
            "image/jpeg"
        )),

        Map.entry(".jpeg", Set.of(
            "image/jpeg"
        )),

        Map.entry(".tif", Set.of(
            "image/tiff"
        )),

        Map.entry(".tiff", Set.of(
            "image/tiff"
        )),

        // Additional office/text formats handled by Apache Tika.
        Map.entry(".doc", Set.of("application/msword")),
        Map.entry(".xls", Set.of("application/vnd.ms-excel")),
        Map.entry(".ppt", Set.of("application/vnd.ms-powerpoint")),
        Map.entry(".odt", Set.of("application/vnd.oasis.opendocument.text")),
        Map.entry(".ods", Set.of("application/vnd.oasis.opendocument.spreadsheet")),
        Map.entry(".odp", Set.of("application/vnd.oasis.opendocument.presentation")),
        Map.entry(".rtf", Set.of("application/rtf", "text/rtf")),
        Map.entry(".md", Set.of("text/markdown", "text/plain")),
        Map.entry(".yaml", Set.of("application/yaml", "text/yaml", "text/plain")),
        Map.entry(".yml", Set.of("application/yaml", "text/yaml", "text/plain")),
        Map.entry(".log", Set.of("text/plain")),

        // Media is retained losslessly and its metadata is indexed.
        Map.entry(".mp4", Set.of("video/mp4")),
        Map.entry(".m4v", Set.of("video/x-m4v", "video/mp4")),
        Map.entry(".mov", Set.of("video/quicktime")),
        Map.entry(".avi", Set.of("video/x-msvideo")),
        Map.entry(".mkv", Set.of("video/x-matroska")),
        Map.entry(".webm", Set.of("video/webm")),
        Map.entry(".mp3", Set.of("audio/mpeg")),
        Map.entry(".wav", Set.of("audio/wav", "audio/x-wav")),
        Map.entry(".m4a", Set.of("audio/mp4", "audio/x-m4a")),
        Map.entry(".flac", Set.of("audio/flac")),
        Map.entry(".gif", Set.of("image/gif")),
        Map.entry(".bmp", Set.of("image/bmp", "image/x-ms-bmp")),
        Map.entry(".webp", Set.of("image/webp")),
        Map.entry(".svg", Set.of("image/svg+xml"))
    );

    private final DocumentRepository repository;
    private final ApplicationEventPublisher eventPublisher;
    private final Tika tika;
    private final DocumentChunkRepository chunkRepository;

    public DocumentService(
            DocumentRepository repository,
            ApplicationEventPublisher eventPublisher,
            DocumentChunkRepository chunkRepository) {

        this.repository = repository;
        this.eventPublisher = eventPublisher;
        this.tika = new Tika();
        this.chunkRepository = chunkRepository;
    }

    @Transactional(rollbackFor = Exception.class)
    public Document uploadDocument(MultipartFile file)
            throws IOException {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "File cannot be empty");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "Maximum file size is 250 MB");
        }

        String fileName = file.getOriginalFilename();

        if (fileName == null || fileName.isBlank()) {
            throw new IllegalArgumentException(
                    "File name is required");
        }

        fileName = fileName.replace('\\', '/');

        fileName = fileName.substring(
                fileName.lastIndexOf('/') + 1
        );

        if (fileName.isBlank()) {
            throw new IllegalArgumentException(
                    "Invalid file name");
        }

        if (fileName.length() > 255) {
            throw new IllegalArgumentException(
                    "File name is too long");
        }

        String lowerName =
                fileName.toLowerCase(Locale.ROOT);

        int dotIndex = lowerName.lastIndexOf('.');

        if (dotIndex < 0) {
            throw new IllegalArgumentException(
                    "File extension is required");
        }

        String extension =
                lowerName.substring(dotIndex);

        Set<String> allowedMimeTypes =
                SUPPORTED_FORMATS.get(extension);

        if (allowedMimeTypes == null) {
            throw new IllegalArgumentException(
                    "Unsupported file extension: "
                    + extension);
        }

        byte[] bytes = file.getBytes();

        if (bytes.length > MAX_FILE_SIZE) {
            throw new IllegalArgumentException(
                    "Maximum file size is 250 MB");
        }

        String fileHash = sha256(bytes);

        var existing = repository.findByFileHash(fileHash);
        if (existing.isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This document has already been uploaded"
            );
        }

        String detectedType = tika.detect(bytes);

        if (!allowedMimeTypes.contains(detectedType)) {
            throw new IllegalArgumentException(
                    "File type does not match extension. "
                    + "Detected: " + detectedType
                    + ", Extension: " + extension);
        }

        Document document = new Document();

        document.setFileName(fileName);
        document.setContentType(detectedType);
        document.setFileSize((long) bytes.length);
        document.setFileData(bytes);
        document.setUploadedAt(LocalDateTime.now());
        document.setFileHash(fileHash);
        document.setProgressPercent(0);

        document.setProcessingStatus(
                DocumentProcessingStatus.QUEUED
        );

        document.setProcessingError(null);
        document.setProcessedAt(null);

        Document saved = repository.save(document);

        // Trigger automatic ingestion after commit.
        eventPublisher.publishEvent(
                new DocumentUploadedEvent(saved.getId())
        );

        return saved;
    }

    private String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    public List<Document> getAllDocuments() {
        return repository.findAll();
    }

    public Document getDocument(Long id) {

        return repository.findById(id)
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Document not found with ID: " + id
                    )
                );
    }

    @Transactional
    public void retryProcessing(Long id) {

        Document document = getDocument(id);

        DocumentProcessingStatus status =
                document.getProcessingStatus();

        if (status != DocumentProcessingStatus.FAILED
                && status != DocumentProcessingStatus.QUEUED
                && status != DocumentProcessingStatus.CANCELLED
                && status != DocumentProcessingStatus.READY) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document is already processing or ready"
            );
        }

        int updated = repository.transitionStatus(
                id,
                status,
                DocumentProcessingStatus.QUEUED,
                null,
                null
        );

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document status changed. Please refresh."
            );
        }

        eventPublisher.publishEvent(
                new DocumentUploadedEvent(id)
        );
    }

    @Transactional
    public void deleteDocument(Long id) {

        Document document = getDocument(id);

        DocumentProcessingStatus status =
                document.getProcessingStatus();

        if (status == DocumentProcessingStatus.INDEXING
                || status == DocumentProcessingStatus.EMBEDDING
                || status == DocumentProcessingStatus.EXTRACTING
                || status == DocumentProcessingStatus.OCR_PROCESSING
                || status == DocumentProcessingStatus.STRUCTURING
                || status == DocumentProcessingStatus.QUEUED) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot delete a document while processing"
            );
        }

        chunkRepository.deleteByDocumentId(id);
        repository.delete(document);
    }

    @Transactional
    public void cancelProcessing(Long id) {
        Document document = getDocument(id);
        Set<DocumentProcessingStatus> cancellable = Set.of(
                DocumentProcessingStatus.QUEUED,
                DocumentProcessingStatus.EXTRACTING,
                DocumentProcessingStatus.OCR_PROCESSING,
                DocumentProcessingStatus.STRUCTURING,
                DocumentProcessingStatus.INDEXING,
                DocumentProcessingStatus.EMBEDDING
        );

        if (!cancellable.contains(document.getProcessingStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document is not in a cancellable state"
            );
        }

        int updated = repository.transitionStatus(
                id,
                document.getProcessingStatus(),
                DocumentProcessingStatus.CANCELLED,
                "Processing cancelled.",
                null
        );

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Document status changed. Please refresh."
            );
        }
    }
}
