package com.chatconnect.repository;

import com.chatconnect.entity.MessageDeletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageDeletionRepository extends JpaRepository<MessageDeletion, Long> {

    boolean existsByMessageIdAndUserId(Long messageId, Long userId);

    @Modifying
    @Query("DELETE FROM MessageDeletion md WHERE md.message.id = :messageId")
    void deleteAllByMessageId(@Param("messageId") Long messageId);
}
