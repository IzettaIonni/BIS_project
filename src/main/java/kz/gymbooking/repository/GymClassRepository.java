package kz.gymbooking.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import kz.gymbooking.domain.GymClass;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface GymClassRepository extends Repository<GymClass, Long> {

    Optional<GymClass> findById(Long id);

    /** Row lock (SELECT ... FOR UPDATE); the caller's transaction keeps it until commit. */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from GymClass c where c.id = :id")
    Optional<GymClass> findByIdForUpdate(@Param("id") Long id);

    GymClass save(GymClass gymClass);

    List<GymClass> findAllByIdIn(Collection<Long> ids);

    @Query(value = "select c from GymClass c where (cast(:from as instant) is null or c.startTime >= :from) "
            + "and (cast(:to as instant) is null or c.startTime < :to) "
            + "and (:trainerId is null or c.trainerId = :trainerId) "
            + "and (cast(:type as string) is null or c.type = :type) "
            + "and (:onlyAvailable = false or (c.status = kz.gymbooking.domain.ClassStatus.SCHEDULED and c.capacity > "
            + "(select count(b) from Booking b where b.classId = c.id "
            + "and b.status in (kz.gymbooking.domain.BookingStatus.BOOKED, kz.gymbooking.domain.BookingStatus.ATTENDED)))) "
            + "order by c.startTime, c.id",
            countQuery = "select count(c) from GymClass c where (cast(:from as instant) is null or c.startTime >= :from) "
                    + "and (cast(:to as instant) is null or c.startTime < :to) "
                    + "and (:trainerId is null or c.trainerId = :trainerId) "
                    + "and (cast(:type as string) is null or c.type = :type) "
                    + "and (:onlyAvailable = false or (c.status = kz.gymbooking.domain.ClassStatus.SCHEDULED "
                    + "and c.capacity > (select count(b) from Booking b where b.classId = c.id "
                    + "and b.status in (kz.gymbooking.domain.BookingStatus.BOOKED, "
                    + "kz.gymbooking.domain.BookingStatus.ATTENDED))))")
    org.springframework.data.domain.Page<GymClass> searchPage(@Param("from") Instant from, @Param("to") Instant to,
                                                              @Param("trainerId") Long trainerId,
                                                              @Param("type") String type,
                                                              @Param("onlyAvailable") boolean onlyAvailable,
                                                              Pageable pageable);

    /**
     * Ordered by start time. Window is from inclusive, to exclusive on startTime; null bounds are open.
     * onlyAvailable keeps SCHEDULED classes with a free seat (BOOKED and ATTENDED bookings occupy seats).
     */
    default Page<GymClass> search(ClassFilter filter, int limit, int offset) {
        return OffsetLimit.toPage(searchPage(filter.from(), filter.to(), filter.trainerId(), filter.type(),
                filter.onlyAvailable(), OffsetLimit.of(limit, offset)));
    }

    /** SCHEDULED classes sharing the trainer or the room whose interval intersects [start, end). */
    @Query("select c from GymClass c where c.status = kz.gymbooking.domain.ClassStatus.SCHEDULED "
            + "and (c.trainerId = :trainerId or c.room = :room) "
            + "and c.startTime < :end and c.endTime > :start "
            + "and (cast(:excludeClassId as long) is null or c.id <> :excludeClassId) order by c.startTime, c.id")
    List<GymClass> findOverlapping(@Param("trainerId") Long trainerId, @Param("room") String room,
                                   @Param("start") Instant start, @Param("end") Instant end,
                                   @Param("excludeClassId") Long excludeClassId);

    /** SCHEDULED classes whose end time is strictly before the instant. */
    @Query("select c from GymClass c where c.status = kz.gymbooking.domain.ClassStatus.SCHEDULED "
            + "and c.endTime < :instant order by c.endTime, c.id")
    List<GymClass> findScheduledEndedBefore(@Param("instant") Instant instant);

    /** Classes starting in [from, to) that the client attended, ordered by start time. */
    @Query("select c from GymClass c where c.startTime >= :from and c.startTime < :to "
            + "and exists (select 1 from Booking b where b.classId = c.id and b.clientId = :clientId "
            + "and b.status = kz.gymbooking.domain.BookingStatus.ATTENDED) order by c.startTime, c.id")
    List<GymClass> findAttendedByClient(@Param("clientId") Long clientId, @Param("from") Instant from,
                                        @Param("to") Instant to);
}
