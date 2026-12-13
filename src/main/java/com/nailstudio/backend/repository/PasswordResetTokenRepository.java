package com.nailstudio.backend.repository;

import com.nailstudio.backend.model.PasswordResetToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select token from PasswordResetToken token where token.tokenHash = :tokenHash and token.expiresAt > :now")
    Optional<PasswordResetToken> findValidTokenForUpdate(
            @Param("tokenHash") String tokenHash,
            @Param("now") LocalDateTime now);

    void deleteByCustomer_Id(Long customerId);

    void deleteByExpiresAtBefore(LocalDateTime expiresAt);
}
