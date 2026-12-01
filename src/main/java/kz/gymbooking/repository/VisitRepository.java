package kz.gymbooking.repository;

import java.time.Instant;

import kz.gymbooking.domain.Visit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface VisitRepository extends Repository<Visit, Long> {

    Visit save(Visit visit);

    @Query(value = "select v from Visit v where (:userId is null or v.userId = :userId) "
            + "and (cast(:from as instant) is null or v.checkedInAt >= :from) "
            + "and (cast(:to as instant) is null or v.checkedInAt < :to) "
            + "order by v.checkedInAt desc, v.id desc",
            countQuery = "select count(v) from Visit v where (:userId is null or v.userId = :userId) "
                    + "and (cast(:from as instant) is null or v.checkedInAt >= :from) "
                    + "and (cast(:to as instant) is null or v.checkedInAt < :to)")
    org.springframework.data.domain.Page<Visit> searchPage(@Param("userId") Long userId,
                                                           @Param("from") Instant from,
                                                           @Param("to") Instant to, Pageable pageable);

    /** Newest first; the window is from inclusive, to exclusive; null bounds are open. */
    default Page<Visit> search(Long userId, Instant from, Instant to, int limit, int offset) {
        return OffsetLimit.toPage(searchPage(userId, from, to, OffsetLimit.of(limit, offset)));
    }
}
