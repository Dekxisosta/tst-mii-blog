package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.mii.blog.security.OpaqueTokens;
import com.mii.blog.support.PostgresTest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class VerificationTokenServiceTest extends PostgresTest {

  @Autowired private VerificationTokenService service;
  @Autowired private VerificationTokenRepository tokens;
  @Autowired private UserRepository users;

  @Test
  void storesOnlyTheHashWithTheLifetimeOfItsType() {
    User user = user("tok_store");

    String email = service.issue(user.getId(), TokenType.EMAIL);
    String reset = service.issue(user.getId(), TokenType.PASSWORD_RESET);

    assertThat(email).hasSize(43).isNotEqualTo(reset);
    assertThat(tokens.findByUserId(user.getId()))
        .extracting(VerificationToken::getTokenHash)
        .containsExactlyInAnyOrder(OpaqueTokens.hash(email), OpaqueTokens.hash(reset));
    assertThat(tokens.findByTokenHash(OpaqueTokens.hash(email)).getExpiresAt())
        .isCloseTo(Instant.now().plus(Duration.ofHours(24)), within(1, ChronoUnit.MINUTES));
    assertThat(tokens.findByTokenHash(OpaqueTokens.hash(reset)).getExpiresAt())
        .isCloseTo(Instant.now().plus(Duration.ofMinutes(30)), within(1, ChronoUnit.MINUTES));
  }

  @Test
  void worksOnlyOnceAndOnlyForItsType() {
    User user = user("tok_once");
    String token = service.issue(user.getId(), TokenType.EMAIL);

    assertRejected(token, TokenType.PASSWORD_RESET);
    assertThat(service.consume(token, TokenType.EMAIL)).isEqualTo(user.getId());
    assertRejected(token, TokenType.EMAIL);
  }

  @Test
  void invalidatesOlderTokensOfTheSameTypeOnly() {
    User user = user("tok_older");
    String reset = service.issue(user.getId(), TokenType.PASSWORD_RESET);
    String first = service.issue(user.getId(), TokenType.EMAIL);
    String second = service.issue(user.getId(), TokenType.EMAIL);

    assertRejected(first, TokenType.EMAIL);
    assertThat(service.consume(second, TokenType.EMAIL)).isEqualTo(user.getId());
    assertThat(service.consume(reset, TokenType.PASSWORD_RESET)).isEqualTo(user.getId());
  }

  @Test
  void rejectsExpiredAndUnknownTokens() {
    User user = user("tok_expired");
    tokens.saveAndFlush(
        new VerificationToken(
            user.getId(),
            TokenType.EMAIL,
            OpaqueTokens.hash("old"),
            Instant.now().minusSeconds(1)));

    assertRejected("old", TokenType.EMAIL);
    assertRejected("unknown", TokenType.EMAIL);
  }

  private void assertRejected(String token, TokenType type) {
    assertThatThrownBy(() -> service.consume(token, type))
        .isInstanceOf(InvalidTokenException.class);
  }

  private User user(String name) {
    return users.saveAndFlush(new User(name, name + "@example.com", "hash"));
  }
}
