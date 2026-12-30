package com.chatconnect.service;

import com.chatconnect.repository.MessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Periodically removes expired disappearing messages so TiDB Cloud stays lean and fast.
 */
@Service
public class CleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(CleanupScheduler.class);
    private final MessageRepository messageRepository;

    public CleanupScheduler(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    @Scheduled(fixedDelay = 3_600_000L, initialDelay = 120_000L)
    @Transactional
    public void purgeExpiredMessages() {
        int removed = messageRepository.deleteExpiredMessages(Instant.now());
        if (removed > 0) {
            log.info("Purged {} expired disappearing messages.", removed);
        }
    }
}
