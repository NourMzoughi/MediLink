package com.medilink.forum.repository;

import com.medilink.forum.entity.ProcessedMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

@Repository
public interface ProcessedMessageRepository extends JpaRepository<ProcessedMessage, UUID> {
    @Modifying
    @Query(value = """
            INSERT INTO forum_processed_message (id, message_type, processed_at)
            VALUES (:id, :type, CURRENT_TIMESTAMP) ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int claim(@Param("id") UUID id, @Param("type") String type);
}
