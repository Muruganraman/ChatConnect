package com.chatconnect.repository;

import com.chatconnect.entity.StarredMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface StarredMessageRepository extends JpaRepository<StarredMessage, Long> {

    Optional<StarredMessage> findByMessageIdAndUserId(Long messageId, Long userId);

    @Query("SELECT s.message.id FROM StarredMessage s WHERE s.user.id = :userId AND s.message.id IN :messageIds")
    Set<Long> findStarredMessageIds(@Param("userId") Long userId, @Param("messageIds") List<Long> messageIds);

    @Query("""
            SELECT s FROM StarredMessage s
            JOIN FETCH s.message m
            JOIN FETCH m.sender
            JOIN FETCH m.conversation
            WHERE s.user.id = :userId
            ORDER BY s.createdAt DESC
            """)
    List<StarredMessage> findAllByUserIdWithMessage(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM StarredMessage s WHERE s.message.id = :messageId")
    void deleteAllByMessageId(@Param("messageId") Long messageId);
}
