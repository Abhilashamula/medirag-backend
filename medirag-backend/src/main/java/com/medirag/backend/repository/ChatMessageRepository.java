package com.medirag.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.medirag.backend.entity.ChatMessage;

public interface ChatMessageRepository
        extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findBySessionIdOrderByCreatedAtAsc(Long sessionId);
    void deleteBySessionId(Long sessionId);
}
