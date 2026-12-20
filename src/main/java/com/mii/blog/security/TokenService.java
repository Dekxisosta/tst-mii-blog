package com.mii.blog.security;

import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Access and refresh tokens of API sign-ins. Only hashes of refresh tokens are stored. */
@Service
public class TokenService {

  private static final Logger log = LoggerFactory.getLogger(TokenService.class);

  private final RefreshTokenRepository tokens;
  private final UserRepository users;
  private final AccessTokens accessTokens;
  private final TransactionTemplate transaction;
  private final Duration refreshTtl;

  TokenService(
      RefreshTokenRepository tokens,
      UserRepository users,
      AccessTokens accessTokens,
      TransactionTemplate transaction,
      JwtProperties jwt) {
    this.tokens = tokens;
    this.users = users;
    this.accessTokens = accessTokens;
    this.transaction = transaction;
    this.refreshTtl = jwt.refreshTtl();
  }

  /**
   * Starts a new family for a user who has just proven their password. The version is the one that
   * password belonged to: if it has changed meanwhile, nothing is issued.
   */
  @Transactional
  public Tokens signIn(UUID userId, int credentialsVersion) {
    User user = users.lockById(userId).orElseThrow();
    if (user.getCredentialsVersion() != credentialsVersion) {
      throw LoginException.invalidCredentials();
    }
    return issue(user, UUID.randomUUID());
  }

  /**
   * Replaces a refresh token. The exception is thrown only after the transaction has committed, so
   * that the revocation of a reused token's family is not rolled back with the failed request.
   */
  public Tokens refresh(String refreshToken) {
    return transaction
        .execute(status -> rotate(OpaqueTokens.hash(refreshToken)))
        .orElseThrow(InvalidRefreshTokenException::new);
  }

  /**
   * Ends the sign-in the token belongs to, if it is the caller's own. Anything else is ignored, so
   * the answer says nothing about other users' tokens.
   */
  @Transactional
  public void signOut(UUID userId, String refreshToken) {
    String hash = OpaqueTokens.hash(refreshToken);
    if (!tokens.findOwner(hash).filter(userId::equals).isPresent()) {
      return;
    }
    users.lockById(userId).orElseThrow();
    UUID familyId = tokens.findByTokenHash(hash).orElseThrow().getFamilyId();
    tokens.revokeFamily(familyId, Instant.now());
  }

  /** Ends every API sign-in of the user. */
  @Transactional
  public void revokeAll(UUID userId) {
    users.lockById(userId).orElseThrow();
    tokens.revokeAll(userId, Instant.now());
  }

  private Optional<Tokens> rotate(String hash) {
    UUID userId = tokens.findOwner(hash).orElse(null);
    if (userId == null) {
      return Optional.empty();
    }
    // One change at a time per user: a concurrent request waits here and then sees our result.
    User user = users.lockById(userId).orElseThrow();
    RefreshToken current = tokens.findByTokenHash(hash).orElseThrow();
    Instant now = Instant.now();
    if (current.getRevokedAt() != null) {
      log.warn("Revoked refresh token presented for user {}; ending that sign-in", userId);
    }
    if (current.getRevokedAt() != null || !user.isEnabled()) {
      tokens.revokeFamily(current.getFamilyId(), now);
      return Optional.empty();
    }
    if (!current.getExpiresAt().isAfter(now)) {
      return Optional.empty();
    }
    current.revoke(now);
    return Optional.of(issue(user, current.getFamilyId()));
  }

  private Tokens issue(User user, UUID familyId) {
    String refreshToken = OpaqueTokens.generate();
    tokens.save(
        new RefreshToken(
            user.getId(),
            familyId,
            OpaqueTokens.hash(refreshToken),
            Instant.now().plus(refreshTtl)));
    return new Tokens(
        accessTokens.issue(user.getId(), user.getCredentialsVersion()),
        "Bearer",
        accessTokens.ttlSeconds(),
        refreshToken);
  }
}
