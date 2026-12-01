package kz.gymbooking.repository;

import java.util.Optional;

import kz.gymbooking.domain.Role;
import kz.gymbooking.domain.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends Repository<User, Long> {

    Optional<User> findById(Long id);

    /** Uses lower(email) so the uq_users_email functional index applies. */
    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    User save(User user);

    @Query(value = "select u from User u where (:role is null or u.role = :role) "
            + "and (cast(:q as string) is null or lower(u.fullName) like lower(concat('%', cast(:q as string), '%')) "
            + "or lower(u.email) like lower(concat('%', cast(:q as string), '%'))) order by u.id",
            countQuery = "select count(u) from User u where (:role is null or u.role = :role) "
                    + "and (cast(:q as string) is null or lower(u.fullName) like lower(concat('%', cast(:q as string), '%')) "
                    + "or lower(u.email) like lower(concat('%', cast(:q as string), '%')))")
    org.springframework.data.domain.Page<User> searchPage(@Param("role") Role role, @Param("q") String q,
                                                          Pageable pageable);

    default Page<User> search(Role role, String q, int limit, int offset) {
        return OffsetLimit.toPage(searchPage(role, q, OffsetLimit.of(limit, offset)));
    }
}
