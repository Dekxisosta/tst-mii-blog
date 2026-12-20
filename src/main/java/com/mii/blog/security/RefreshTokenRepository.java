package com.mii.blog.security;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

  List<RefreshToken> findByUserId(UUID userId);

  Optional<RefreshToken> findByTokenHash(String tokenHash);

  /** Reads only the owner, so that the token itself can be loaded after the lock is held. */
  @Query("select t.userId from RefreshToken t where t.tokenHash = :tokenHash")
  Optional<UUID> findOwner(String tokenHash);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update RefreshToken t set t.revokedAt = :now, t.updatedAt = :now"
          + " where t.familyId = :familyId and t.revokedAt is null")
  void revokeFamily(UUID familyId, Instant now);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      "update RefreshToken t set t.revokedAt = :now, t.updatedAt = :now"
          + " where t.userId = :userId and t.revokedAt is null")
  void revokeAll(UUID userId, Instant now);
}
