package com.mii.blog.security;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** The lockout after failed sign-ins, in the database so that every instance sees it. */
@Component
@EnableConfigurationProperties(LockoutProperties.class)
public class LoginAttempts {

  // One statement, so that parallel attempts queue on the row and each gets its own number. A lock
  // is not extended by further attempts, and counting starts again once it has passed.
  private static final String COUNT =
      """
      insert into login_attempts as a
          (account_key, attempts, locked_until, created_at, updated_at)
      values (?, 1, null, now(), now())
      on conflict (account_key) do update set
          attempts = case when a.locked_until <= now() then 1 else a.attempts + 1 end,
          locked_until = case
              when a.locked_until > now() then a.locked_until
              when a.locked_until is null and a.attempts + 1 >= ?
                  then now() + make_interval(secs => ?)
          end,
          updated_at = now()
      returning attempts, coalesce(extract(epoch from locked_until - now()), 0)
      """;

  private final JdbcTemplate jdbc;
  private final LockoutProperties properties;

  LoginAttempts(JdbcTemplate jdbc, LockoutProperties properties) {
    this.jdbc = jdbc;
    this.properties = properties;
  }

  /** A known account has one counter, whether the username or the email was typed. */
  static String key(Optional<UUID> userId, String normalizedLogin) {
    return OpaqueTokens.hash(userId.map(id -> "id:" + id).orElse("login:" + normalizedLogin));
  }

  /**
   * Counts an attempt before the password is looked at; {@link #clear} takes it back after a right
   * one. Counting afterwards would let parallel guesses all pass.
   *
   * @throws AccountLockedException when no attempt is left
   */
  void count(String key) {
    jdbc.query(
        COUNT,
        row -> {
          if (row.getInt(1) > properties.maxFailures()) {
            throw new AccountLockedException(Duration.ofMillis((long) (row.getDouble(2) * 1000)));
          }
        },
        key,
        properties.maxFailures(),
        (double) properties.duration().toSeconds());
  }

  void clear(String key) {
    jdbc.update("delete from login_attempts where account_key = ?", key);
  }

  /** Lifts the lockout of an account, as a password reset does. */
  public void clear(UUID userId) {
    clear(key(Optional.of(userId), ""));
  }

  /** Forgets counters nobody has touched for a day, so that made-up logins do not pile up. */
  @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
  void purge() {
    jdbc.update(
        "delete from login_attempts where updated_at < now() - interval '1 day'"
            + " and (locked_until is null or locked_until < now())");
  }
}
