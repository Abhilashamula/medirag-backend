package com.medirag.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.medirag.backend.entity.ChatSession;

public interface ChatSessionRepository
        extends JpaRepository<ChatSession, Long> {
    List<ChatSession> findAllByOrderByUpdatedAtDesc();
}
