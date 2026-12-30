package com.chatconnect.repository;

import com.chatconnect.entity.OtpVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OtpVerificationRepository extends JpaRepository<OtpVerification, Long> {

    Optional<OtpVerification> findFirstByPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(
            String purpose, String target
    );

    Optional<OtpVerification> findFirstByUserIdAndPurposeAndTargetAndUsedFalseOrderByCreatedAtDesc(
            Long userId, String purpose, String target
    );
}
