package com.medilink.forum.repository;

import com.medilink.forum.entity.ForumNotification;
import com.medilink.forum.entity.ForumNotification.Audience;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ForumNotificationRepository extends JpaRepository<ForumNotification, Long> {

    boolean existsByEventId(UUID eventId);

    @Query("""
            select n from ForumNotification n
            where n.audience in :audiences
               or (n.audience = :personal and n.recipientId = :userId)
            order by n.createdAt desc, n.id desc
            """)
    List<ForumNotification> findVisible(@Param("audiences") Collection<Audience> audiences,
                                        @Param("personal") Audience personal,
                                        @Param("userId") Long userId,
                                        Pageable pageable);

    /** Notifications pour tous + celles adressées à userId + (si staff) celles des modérateurs. */
    default List<ForumNotification> findVisibleTo(Long userId, boolean staff, Pageable pageable) {
        List<Audience> audiences = staff ? List.of(Audience.ALL, Audience.STAFF) : List.of(Audience.ALL);
        return findVisible(audiences, Audience.USER, userId, pageable);
    }
}
