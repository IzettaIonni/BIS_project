package kz.gymbooking.repository;

import java.time.Instant;

import kz.gymbooking.domain.UsedQrNonce;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UsedQrNonceRepository extends Repository<UsedQrNonce, String> {

    boolean existsByNonce(String nonce);

    @Transactional
    @Modifying
    @Query(value = "INSERT INTO used_qr_nonces (nonce, expires_at) VALUES (:nonce, :expiresAt) "
            + "ON CONFLICT (nonce) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("nonce") String nonce, @Param("expiresAt") Instant expiresAt);

    /** Atomically records the nonce; returns false if it was already present. */
    default boolean markUsed(String nonce, Instant expiresAt) {
        return insertIfAbsent(nonce, expiresAt) == 1;
    }

    /** Removes nonces whose expiresAt is at or before now; returns the number of rows deleted. */
    @Transactional
    @Modifying
    @Query("delete from UsedQrNonce n where n.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
