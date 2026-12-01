package kz.gymbooking.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import kz.gymbooking.domain.Membership;
import kz.gymbooking.domain.MembershipStatus;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends Repository<Membership, Long> {

    Membership save(Membership membership);

    /** Ordered by startDate descending. */
    @Query("select m from Membership m where m.clientId = :clientId order by m.startDate desc, m.id desc")
    List<Membership> findByClientId(@Param("clientId") Long clientId);

    @Query("select m from Membership m where m.clientId = :clientId and m.status in :statuses "
            + "order by m.startDate desc, m.id desc")
    List<Membership> findByClientIdAndStatusIn(@Param("clientId") Long clientId,
                                               @Param("statuses") Collection<MembershipStatus> statuses);

    /** ACTIVE memberships whose endDate is strictly before the given date. */
    @Query("select m from Membership m where m.status = kz.gymbooking.domain.MembershipStatus.ACTIVE "
            + "and m.endDate < :date order by m.id")
    List<Membership> findActiveEndedBefore(@Param("date") LocalDate date);
}
