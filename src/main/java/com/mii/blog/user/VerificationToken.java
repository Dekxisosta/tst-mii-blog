package com.mii.blog.user;

import com.mii.blog.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "verification_tokens")
public class VerificationToken extends BaseEntity {

  @Column(nullable = false, updatable = false)
  private UUID userId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 20)
  private TokenType type;

  @Column(nullable = false, updatable = false, length = 64)
  private String tokenHash;

  @Column(nullable = false, updatable = false)
  private Instant expiresAt;

  private Instant usedAt;

  protected VerificationToken() {}

  VerificationToken(UUID userId, TokenType type, String tokenHash, Instant expiresAt) {
    this.userId = userId;
    this.type = type;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
  }

  public UUID getUserId() {
    return userId;
  }

  public Instant getExpiresAt() {
    return expiresAt;
  }

  public String getTokenHash() {
    return tokenHash;
  }
}
