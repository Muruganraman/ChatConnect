package com.chatconnect.repository;

import com.chatconnect.entity.Message;
import com.chatconnect.entity.MessageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @Query(value = """
            SELECT m FROM Message m
            JOIN FETCH m.sender
            WHERE m.conversation.id = :conversationId
              AND (m.expiresAt IS NULL OR m.expiresAt > :now)
              AND NOT EXISTS (
                  SELECT 1 FROM MessageDeletion md
                  WHERE md.message.id = m.id AND md.user.id = :userId
              )
            ORDER BY m.createdAt DESC, m.id DESC
            """,
            countQuery = """
            SELECT COUNT(m) FROM Message m
            WHERE m.conversation.id = :conversationId
              AND (m.expiresAt IS NULL OR m.expiresAt > :now)
              AND NOT EXISTS (
                  SELECT 1 FROM MessageDeletion md
                  WHERE md.message.id = m.id AND md.user.id = :userId
              )
            """)
    Page<Message> findByConversationIdOrderByNewestForUser(@Param("conversationId") Long conversationId,
                                                           @Param("userId") Long userId,
                                                           @Param("now") Instant now,
                                                           Pageable pageable);

    @Query("""
            SELECT m FROM Message m
            JOIN FETCH m.sender
            WHERE m.conversation.id = :conversationId
              AND (m.expiresAt IS NULL OR m.expiresAt > :now)
              AND NOT EXISTS (
                  SELECT 1 FROM MessageDeletion md
                  WHERE md.message.id = m.id AND md.user.id = :userId
              )
            ORDER BY m.createdAt DESC, m.id DESC
            """)
    List<Message> findLatestVisibleForUser(@Param("conversationId") Long conversationId,
                                           @Param("userId") Long userId,
                                           @Param("now") Instant now,
                                           Pageable pageable);

    @Modifying
    @Query("DELETE FROM Message m WHERE m.expiresAt IS NOT NULL AND m.expiresAt <= :now")
    int deleteExpiredMessages(@Param("now") Instant now);

    Optional<Message> findFirstByConversationIdOrderByCreatedAtDescIdDesc(Long conversationId);

    @Query("""
            SELECT COUNT(m) FROM Message m
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :userId
              AND m.status <> com.chatconnect.entity.MessageStatus.READ
              AND NOT EXISTS (
                  SELECT 1 FROM MessageDeletion md
                  WHERE md.message.id = m.id AND md.user.id = :userId
              )
            """)
    long countUnreadMessages(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    @Query("""
            SELECT m.id FROM Message m
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :readerId
              AND m.status <> :targetStatus
            """)
    List<Long> findIdsToMarkStatus(@Param("conversationId") Long conversationId,
                                   @Param("readerId") Long readerId,
                                   @Param("targetStatus") MessageStatus targetStatus);

    @Query("""
            SELECT m.id FROM Message m
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :recipientId
              AND m.status = com.chatconnect.entity.MessageStatus.SENT
            """)
    List<Long> findUndeliveredMessageIds(@Param("conversationId") Long conversationId,
                                         @Param("recipientId") Long recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Message m SET m.status = :status
            WHERE m.id IN :ids
            """)
    int updateStatusByIds(@Param("ids") List<Long> ids, @Param("status") MessageStatus status);

    @Query("""
            SELECT m FROM Message m
            JOIN FETCH m.sender
            JOIN FETCH m.conversation
            WHERE m.id = :messageId
            """)
    Optional<Message> findByIdWithSenderAndConversation(@Param("messageId") Long messageId);
}
