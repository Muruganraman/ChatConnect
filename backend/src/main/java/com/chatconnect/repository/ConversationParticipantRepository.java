package com.chatconnect.repository;

import com.chatconnect.entity.ConversationParticipant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationParticipantRepository extends JpaRepository<ConversationParticipant, Long> {

    boolean existsByConversationIdAndUserId(Long conversationId, Long userId);

    long countByConversationId(Long conversationId);

    @Query("""
            SELECT cp FROM ConversationParticipant cp
            JOIN FETCH cp.user
            JOIN FETCH cp.conversation
            WHERE cp.conversation.id = :conversationId
            ORDER BY cp.slot ASC
            """)
    List<ConversationParticipant> findByConversationIdWithUsers(@Param("conversationId") Long conversationId);

    @Query("""
            SELECT cp FROM ConversationParticipant cp
            JOIN FETCH cp.conversation
            WHERE cp.user.id = :userId
            """)
    List<ConversationParticipant> findByUserIdWithConversation(@Param("userId") Long userId);

    @Query("""
            SELECT cp.user.id FROM ConversationParticipant cp
            WHERE cp.conversation.id = :conversationId AND cp.user.id <> :userId
            """)
    Optional<Long> findOtherParticipantId(@Param("conversationId") Long conversationId,
                                          @Param("userId") Long userId);

    @Query("""
            SELECT DISTINCT peer.user.id FROM ConversationParticipant mine
            JOIN ConversationParticipant peer
              ON peer.conversation.id = mine.conversation.id
             AND peer.user.id <> mine.user.id
            WHERE mine.user.id = :userId
            """)
    List<Long> findAllPeerUserIds(@Param("userId") Long userId);
}
