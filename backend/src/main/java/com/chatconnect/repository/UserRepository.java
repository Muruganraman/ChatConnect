package com.chatconnect.repository;

import com.chatconnect.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    Optional<User> findByUsernameIgnoreCase(String username);

    Optional<User> findByMobileNumber(String mobileNumber);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByMobileNumber(String mobileNumber);

    @Query("""
            SELECT u FROM User u
            WHERE u.id <> :currentUserId
              AND (LOWER(u.username) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR u.mobileNumber LIKE CONCAT('%', :query, '%'))
            ORDER BY u.username ASC
            """)
    List<User> searchUsers(@Param("query") String query, @Param("currentUserId") Long currentUserId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE User u SET u.lastSeen = :lastSeen WHERE u.id = :userId")
    void updateLastSeen(@Param("userId") Long userId, @Param("lastSeen") Instant lastSeen);
}
