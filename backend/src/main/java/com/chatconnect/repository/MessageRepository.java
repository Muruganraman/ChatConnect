package com.chatconnect.repository;

import com.chatconnect.entity.Message;
import com.chatconnect.entity.MessageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @Query(value = """
            SELECT m FROM Message m
            JOIN FETCH m.sender
            WHERE m.conversation.id = :conversationId
            ORDER BY m.createdAt DESC, m.id DESC
            """,
            countQuery = "SELECT COUNT(m) FROM Message m WHERE m.conversation.id = :conversationId")
    Page<Message> findByConversationIdOrderByNewest(@Param("conversationId") Long conversationId, Pageable pageable);

    Optional<Message> findFirstByConversationIdOrderByCreatedAtDescIdDesc(Long conversationId);

    @Query("""
            SELECT COUNT(m) FROM Message m
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :userId
              AND m.status <> com.chatconnect.entity.MessageStatus.READ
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
