package com.medirag.backend.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medirag.backend.entity.ChatMessage;
import com.medirag.backend.entity.ChatSession;
import com.medirag.backend.repository.ChatMessageRepository;
import com.medirag.backend.repository.ChatSessionRepository;

@Service
public class ChatHistoryService {

    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;

    public ChatHistoryService(
            ChatSessionRepository sessionRepository,
            ChatMessageRepository messageRepository) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public ChatSession createSession(String title) {
        String safeTitle = title == null || title.isBlank()
                ? "New chat"
                : title.trim().substring(0, Math.min(title.trim().length(), 200));
        return sessionRepository.save(new ChatSession(safeTitle));
    }

    @Transactional
    public ChatSession getOrCreateSession(Long sessionId) {
        if (sessionId == null) {
            return createSession("New chat");
        }
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Chat session not found"));
    }

    @Transactional
    public void addMessage(
            ChatSession session,
            String role,
            String content) {
        messageRepository.save(new ChatMessage(session, role, content));
        if ("user".equalsIgnoreCase(role)
                && (session.getTitle() == null
                    || session.getTitle().isBlank()
                    || "New chat".equals(session.getTitle()))) {
            String title = content == null ? "New chat" : content.trim();
            session.setTitle(title.substring(0, Math.min(title.length(), 80)));
        }
        session.setUpdatedAt(LocalDateTime.now());
        sessionRepository.save(session);
    }

    public List<ChatSession> listSessions() {
        return sessionRepository.findAllByOrderByUpdatedAtDesc();
    }

    public List<ChatMessage> listMessages(Long sessionId) {
        if (!sessionRepository.existsById(sessionId)) {
            throw new IllegalArgumentException("Chat session not found");
        }
        return messageRepository.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    @Transactional
    public void deleteSession(Long sessionId) {
        ChatSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Chat session not found"));
        messageRepository.deleteBySessionId(sessionId);
        sessionRepository.delete(session);
    }
}
