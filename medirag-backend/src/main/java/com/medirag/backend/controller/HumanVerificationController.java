package com.medirag.backend.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.medirag.backend.entity.HumanVerification;
import com.medirag.backend.repository.HumanVerificationRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/documents")
public class HumanVerificationController {

    private final HumanVerificationRepository repository;

    public HumanVerificationController(
            HumanVerificationRepository repository) {
        this.repository = repository;
    }

    public record VerificationRequest(
            @NotBlank @Size(max = 200) String blockKey,
            @Size(max = 10000) String originalValue,
            @Size(max = 10000) String verifiedValue,
            @NotBlank @Size(max = 30) String status,
            @Size(max = 200) String verifiedBy,
            @Size(max = 10000) String notes
    ) {}

    @PostMapping("/{documentId}/verifications")
    public ResponseEntity<HumanVerification> verify(
            @PathVariable Long documentId,
            @Valid @RequestBody VerificationRequest request) {
        HumanVerification verification = new HumanVerification();
        verification.setDocumentId(documentId);
        verification.setBlockKey(request.blockKey());
        verification.setOriginalValue(request.originalValue());
        verification.setVerifiedValue(request.verifiedValue());
        verification.setStatus(request.status());
        verification.setVerifiedBy(request.verifiedBy());
        verification.setNotes(request.notes());
        return ResponseEntity.ok(repository.save(verification));
    }

    @GetMapping("/{documentId}/verifications")
    public ResponseEntity<List<HumanVerification>> list(
            @PathVariable Long documentId) {
        return ResponseEntity.ok(
                repository.findByDocumentIdOrderByVerifiedAtDesc(documentId));
    }

    @DeleteMapping("/{documentId}/verifications/{verificationId}")
    public ResponseEntity<Void> delete(
            @PathVariable Long documentId,
            @PathVariable Long verificationId) {
        repository.findById(verificationId).ifPresent(existing -> {
            if (existing.getDocumentId().equals(documentId)) {
                repository.delete(existing);
            }
        });
        return ResponseEntity.noContent().build();
    }
}
