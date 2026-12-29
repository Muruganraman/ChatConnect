package com.chatconnect.repository;

import com.chatconnect.entity.StoredMedia;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredMediaRepository extends JpaRepository<StoredMedia, String> {
}
