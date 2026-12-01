package kz.gymbooking.repository;

import java.util.List;
import java.util.Optional;

import kz.gymbooking.domain.MembershipPlan;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface MembershipPlanRepository extends Repository<MembershipPlan, Long> {

    @Query("select p from MembershipPlan p order by p.id")
    List<MembershipPlan> findAll();

    Optional<MembershipPlan> findById(Long id);
}
