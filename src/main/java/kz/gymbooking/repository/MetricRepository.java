package kz.gymbooking.repository;

import java.time.Instant;
import java.util.List;

import kz.gymbooking.domain.Metric;
import kz.gymbooking.domain.MetricType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MetricRepository extends Repository<Metric, Long> {

    List<Metric> saveAll(Iterable<Metric> metrics);

    /**
     * Metrics of a user ordered by recordedAt then id. The window is {@code from} inclusive and {@code to}
     * exclusive ({@code from <= recordedAt < to}); null type or bounds are open.
     */
    @Query("select m from Metric m where m.userId = :userId "
            + "and (:type is null or m.type = :type) "
            + "and (cast(:from as instant) is null or m.recordedAt >= :from) "
            + "and (cast(:to as instant) is null or m.recordedAt < :to) "
            + "order by m.recordedAt, m.id")
    List<Metric> search(@Param("userId") Long userId, @Param("type") MetricType type,
                        @Param("from") Instant from, @Param("to") Instant to);

    /**
     * Average, maximum, sum and count of one metric type over {@code from <= recordedAt < to}. For an empty
     * window count is 0 and the other values are null.
     */
    @Query("select new kz.gymbooking.repository.MetricStats(avg(m.value), max(m.value), sum(m.value), count(m)) "
            + "from Metric m where m.userId = :userId and m.type = :type "
            + "and m.recordedAt >= :from and m.recordedAt < :to")
    MetricStats stats(@Param("userId") Long userId, @Param("type") MetricType type,
                      @Param("from") Instant from, @Param("to") Instant to);
}
