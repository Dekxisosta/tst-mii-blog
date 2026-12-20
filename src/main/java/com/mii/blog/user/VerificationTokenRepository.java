package com.mii.blog.user;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface VerificationTokenRepository extends JpaRepository<VerificationToken, UUID> {

  List<VerificationToken> findByUserId(UUID userId);

  VerificationToken findByTokenHash(String tokenHash);

  /** Reads only the owner, so that the user can be locked before the token is touched. */
  @Query("select t.userId from VerificationToken t where t.tokenHash = :tokenHash")
  Optional<UUID> findOwner(String tokenHash);

  /** Checks and uses the token in one statement, so that only one of two requests can win. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update VerificationToken t set t.usedAt = :now, t.updatedAt = :now"
          + " where t.tokenHash = :tokenHash and t.type = :type"
          + " and t.usedAt is null and t.expiresAt > :now")
  int use(String tokenHash, TokenType type, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update VerificationToken t set t.usedAt = :now, t.updatedAt = :now"
          + " where t.userId = :userId and t.type = :type and t.usedAt is null")
  void useAll(UUID userId, TokenType type, Instant now);
}
