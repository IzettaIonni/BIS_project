package kz.gymbooking.repository;

import java.time.Instant;
import java.util.List;

import kz.gymbooking.domain.AssistantMessage;
import kz.gymbooking.domain.MessageRole;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AssistantMessageRepository extends Repository<AssistantMessage, Long> {

    AssistantMessage save(AssistantMessage message);

    @Query("select m from AssistantMessage m where m.userId = :userId order by m.createdAt desc, m.id desc")
    List<AssistantMessage> findRecentPage(@Param("userId") Long userId, Pageable pageable);

    /** The user's own messages of both roles, newest first, at most {@code limit}. */
    default List<AssistantMessage> findRecent(Long userId, int limit) {
        return findRecentPage(userId, OffsetLimit.of(limit, 0));
    }

    /** Messages of the role created strictly after {@code after}. */
    long countByUserIdAndRoleAndCreatedAtAfter(Long userId, MessageRole role, Instant after);
}
