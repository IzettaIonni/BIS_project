package kz.gymbooking.repository;

import java.util.Optional;

import kz.gymbooking.domain.Trainer;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface TrainerRepository extends Repository<Trainer, Long> {

    Optional<Trainer> findById(Long id);

    Optional<Trainer> findByUserId(Long userId);

    Trainer save(Trainer trainer);

    @Query(value = "select t from Trainer t where cast(:specialization as string) is null or exists "
            + "(select 1 from t.specializations s where lower(s) = lower(cast(:specialization as string))) order by t.id",
            countQuery = "select count(t) from Trainer t where cast(:specialization as string) is null or exists "
                    + "(select 1 from t.specializations s where lower(s) = lower(cast(:specialization as string)))")
    org.springframework.data.domain.Page<Trainer> searchPage(@Param("specialization") String specialization,
                                                             Pageable pageable);

    default Page<Trainer> search(String specialization, int limit, int offset) {
        return OffsetLimit.toPage(searchPage(specialization, OffsetLimit.of(limit, offset)));
    }
}
