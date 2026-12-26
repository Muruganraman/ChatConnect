package com.chatconnect.repository;

import com.chatconnect.entity.StatusView;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface StatusViewRepository extends JpaRepository<StatusView, Long> {

    boolean existsByStatusIdAndViewerId(Long statusId, Long viewerId);

    long countByStatusId(Long statusId);

    List<StatusView> findByStatusIdIn(Collection<Long> statusIds);

    void deleteByStatusId(Long statusId);
}
