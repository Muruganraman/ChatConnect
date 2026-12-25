package com.chatconnect.repository;

import com.chatconnect.entity.BlockedUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BlockedUserRepository extends JpaRepository<BlockedUser, Long> {

    boolean existsByBlockerIdAndBlockedUserId(Long blockerId, Long blockedUserId);

    Optional<BlockedUser> findByBlockerIdAndBlockedUserId(Long blockerId, Long blockedUserId);

    void deleteByBlockerIdAndBlockedUserId(Long blockerId, Long blockedUserId);

    @Query("""
            SELECT COUNT(b) > 0 FROM BlockedUser b
            WHERE (b.blocker.id = :userA AND b.blockedUser.id = :userB)
               OR (b.blocker.id = :userB AND b.blockedUser.id = :userA)
            """)
    boolean isBlockedEitherWay(@Param("userA") Long userA, @Param("userB") Long userB);

    @Query("""
            SELECT b FROM BlockedUser b
            JOIN FETCH b.blockedUser
            WHERE b.blocker.id = :blockerId
            ORDER BY b.createdAt DESC
            """)
    List<BlockedUser> findAllByBlockerIdWithUser(@Param("blockerId") Long blockerId);
}
