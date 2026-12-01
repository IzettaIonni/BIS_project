package kz.gymbooking.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import kz.gymbooking.domain.Booking;
import kz.gymbooking.domain.BookingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends Repository<Booking, Long> {

    Optional<Booking> findById(Long id);

    Booking save(Booking booking);

    /** Counts bookings in status BOOKED or ATTENDED. */
    @Query("select count(b) from Booking b where b.classId = :classId "
            + "and b.status in (kz.gymbooking.domain.BookingStatus.BOOKED, kz.gymbooking.domain.BookingStatus.ATTENDED)")
    long countActiveByClassId(@Param("classId") Long classId);

    @Query("select b from Booking b where b.clientId = :clientId and b.classId = :classId "
            + "and b.status = kz.gymbooking.domain.BookingStatus.BOOKED")
    Optional<Booking> findActiveByClientIdAndClassId(@Param("clientId") Long clientId,
                                                     @Param("classId") Long classId);

    Optional<Booking> findByClientIdAndIdempotencyKey(Long clientId, UUID idempotencyKey);

    @Query("select b from Booking b where b.classId = :classId order by b.id")
    List<Booking> findByClassId(@Param("classId") Long classId);

    @Query("select b from Booking b where b.classId = :classId and b.status = :status order by b.id")
    List<Booking> findByClassIdAndStatus(@Param("classId") Long classId, @Param("status") BookingStatus status);

    @Query(value = "select b from Booking b, GymClass c where c.id = b.classId and b.clientId = :clientId "
            + "and (:status is null or b.status = :status) "
            + "and (:timeMode = 0 or (:timeMode = 1 and c.startTime > :now) "
            + "or (:timeMode = 2 and c.startTime <= :now)) "
            + "order by c.startTime, b.id",
            countQuery = "select count(b) from Booking b, GymClass c where c.id = b.classId and b.clientId = :clientId "
                    + "and (:status is null or b.status = :status) "
                    + "and (:timeMode = 0 or (:timeMode = 1 and c.startTime > :now) "
                    + "or (:timeMode = 2 and c.startTime <= :now))")
    org.springframework.data.domain.Page<Booking> searchByClientPage(@Param("clientId") Long clientId,
                                                                     @Param("status") BookingStatus status,
                                                                     @Param("timeMode") int timeMode,
                                                                     @Param("now") Instant now, Pageable pageable);

    /**
     * Ordered by class start time. upcoming true means the class starts after now, false means it started at or
     * before now, null means no time filter.
     */
    default Page<Booking> searchByClient(Long clientId, BookingStatus status, Boolean upcoming, Instant now,
                                         int limit, int offset) {
        return OffsetLimit.toPage(searchByClientPage(clientId, status, upcoming == null ? 0 : upcoming ? 1 : 2, now,
                OffsetLimit.of(limit, offset)));
    }

    /** BOOKED bookings of the client whose class starts in [from, to), ordered by class start time. */
    @Query("select b from Booking b, GymClass c where c.id = b.classId and b.clientId = :clientId "
            + "and b.status = kz.gymbooking.domain.BookingStatus.BOOKED "
            + "and c.startTime >= :from and c.startTime < :to order by c.startTime, b.id")
    List<Booking> findBookedByClientWithClassStartBetween(@Param("clientId") Long clientId,
                                                          @Param("from") Instant from, @Param("to") Instant to);

    /** Bookings of any status whose class starts in [from, to), ordered by class start time. */
    @Query("select b from Booking b, GymClass c where c.id = b.classId and b.clientId = :clientId "
            + "and c.startTime >= :from and c.startTime < :to order by c.startTime, b.id")
    List<Booking> findByClientIdAndClassStartBetween(@Param("clientId") Long clientId,
                                                     @Param("from") Instant from, @Param("to") Instant to);
}
