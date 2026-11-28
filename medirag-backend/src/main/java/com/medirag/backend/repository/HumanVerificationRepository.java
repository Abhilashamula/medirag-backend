package com.medirag.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.medirag.backend.entity.HumanVerification;

public interface HumanVerificationRepository
        extends JpaRepository<HumanVerification, Long> {
    List<HumanVerification> findByDocumentIdOrderByVerifiedAtDesc(
            Long documentId);
}
