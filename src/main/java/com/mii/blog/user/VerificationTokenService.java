package com.mii.blog.user;

import com.mii.blog.security.OpaqueTokens;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Single-use tokens for email verification and password reset. */
@Service
@Transactional
public class VerificationTokenService {

  private final VerificationTokenRepository tokens;
  private final UserRepository users;

  VerificationTokenService(VerificationTokenRepository tokens, UserRepository users) {
    this.tokens = tokens;
    this.users = users;
  }

  /** Returns the new token and invalidates the older ones of the same type. */
  public String issue(UUID userId, TokenType type) {
    users.lockById(userId).orElseThrow();
    Instant now = Instant.now();
    tokens.useAll(userId, type, now);
    String token = OpaqueTokens.generate();
    tokens.save(
        new VerificationToken(userId, type, OpaqueTokens.hash(token), now.plus(type.lifetime())));
    return token;
  }

  /** Uses the token up and returns the id of its user. */
  public UUID consume(String token, TokenType type) {
    String hash = OpaqueTokens.hash(token);
    if (tokens.use(hash, type, Instant.now()) != 1) {
      throw new InvalidTokenException();
    }
    return tokens.findByTokenHash(hash).getUserId();
  }
}
