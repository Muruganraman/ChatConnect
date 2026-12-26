package com.chatconnect.repository;

import com.chatconnect.entity.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StatusRepository extends JpaRepository<Status, Long> {

    @Query("""
            SELECT s FROM Status s
            JOIN FETCH s.user
            WHERE s.user.id IN :userIds
              AND s.expiresAt > :now
            ORDER BY s.createdAt DESC, s.id DESC
            """)
    List<Status> findActiveByUserIds(@Param("userIds") Collection<Long> userIds, @Param("now") Instant now);

    @Query("""
            SELECT s FROM Status s
            JOIN FETCH s.user
            WHERE s.id = :statusId
            """)
    Optional<Status> findByIdWithUser(@Param("statusId") Long statusId);
}
