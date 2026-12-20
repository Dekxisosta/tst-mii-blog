package com.mii.blog.security;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Access and refresh tokens of API sign-ins. Only hashes of refresh tokens are stored. */
@Service
public class TokenService {

  private final RefreshTokenRepository tokens;
  private final AccessTokens accessTokens;
  private final Duration refreshTtl;

  TokenService(RefreshTokenRepository tokens, AccessTokens accessTokens, JwtProperties jwt) {
    this.tokens = tokens;
    this.accessTokens = accessTokens;
    this.refreshTtl = jwt.refreshTtl();
  }

  /** Starts a new family for a user who has just proven their password. */
  @Transactional
  public Tokens signIn(UUID userId) {
    return issue(userId, UUID.randomUUID());
  }

  private Tokens issue(UUID userId, UUID familyId) {
    String refreshToken = OpaqueTokens.generate();
    tokens.save(
        new RefreshToken(
            userId, familyId, OpaqueTokens.hash(refreshToken), Instant.now().plus(refreshTtl)));
    return new Tokens(
        accessTokens.issue(userId), "Bearer", accessTokens.ttlSeconds(), refreshToken);
  }
}
