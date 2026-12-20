package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.mii.blog.support.PostgresTest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Not transactional: what matters is what each call commits, and races need real commits. */
@SpringBootTest
class ResetTokenRulesTest extends PostgresTest {

  private static final String NEW = "another horse battery";

  @Autowired private UserRepository users;
  @Autowired private VerificationTokenService tokens;
  @Autowired private PasswordResetService reset;
  @Autowired private PasswordEncoder passwords;
  @Autowired private JdbcTemplate jdbc;

  @RepeatedTest(5)
  void letsOnlyOneOfTwoParallelResetsUseTheToken() throws Exception {
    UUID user = user();
    String token = tokens.issue(user, TokenType.PASSWORD_RESET);

    assertThat(concurrentResets(token, token)).isEqualTo(1);
  }

  @Test
  void anOlderResetTokenDiesWhenANewerOneIsIssued() {
    UUID user = user();
    String older = tokens.issue(user, TokenType.PASSWORD_RESET);
    String newer = tokens.issue(user, TokenType.PASSWORD_RESET);

    assertThatThrownBy(() -> reset.reset(older, NEW)).isInstanceOf(InvalidTokenException.class);
    reset.reset(newer, NEW);
  }

  @Test
  void keepsTheTwoTokenTypesApart() {
    UUID user = user();
    String email = tokens.issue(user, TokenType.EMAIL);
    String resetToken = tokens.issue(user, TokenType.PASSWORD_RESET);

    // A verification link must not set a password, and a reset link must not verify by the
    // verification path. Neither is used up by the wrong attempt.
    assertThatThrownBy(() -> reset.reset(email, NEW)).isInstanceOf(InvalidTokenException.class);
    assertThatThrownBy(() -> tokens.consume(resetToken, TokenType.EMAIL))
        .isInstanceOf(InvalidTokenException.class);
    reset.reset(resetToken, NEW);
  }

  @Test
  void aResetTokenLivesThirtyMinutes() {
    UUID user = user();
    tokens.issue(user, TokenType.PASSWORD_RESET);

    Instant expires =
        jdbc.queryForObject(
                "select expires_at from verification_tokens"
                    + " where user_id = ? and type = 'PASSWORD_RESET' and used_at is null",
                Timestamp.class,
                user)
            .toInstant();
    Instant now = Instant.now();
    assertThat(Duration.between(now, expires))
        .isBetween(Duration.ofMinutes(29), Duration.ofMinutes(31));
  }

  /** Resets with the same token at the same moment and returns how many succeeded. */
  private long concurrentResets(String one, String other) throws Exception {
    CyclicBarrier start = new CyclicBarrier(2);
    ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      List<Future<Boolean>> results = new ArrayList<>();
      for (String token : List.of(one, other)) {
        results.add(
            executor.submit(() -> {
              start.await();
              try {
                reset.reset(token, NEW);
                return true;
              } catch (InvalidTokenException e) {
                return false;
              }
            }));
      }
      long succeeded = 0;
      for (Future<Boolean> result : results) {
        succeeded += result.get() ? 1 : 0;
      }
      return succeeded;
    } finally {
      executor.shutdownNow();
    }
  }

  private UUID user() {
    String name = "rst_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode("correct horse battery"));
    user.setEmailVerified(true);
    return users.saveAndFlush(user).getId();
  }
}
