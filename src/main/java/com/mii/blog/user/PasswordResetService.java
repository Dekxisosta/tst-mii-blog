package com.mii.blog.user;

import com.mii.blog.common.config.MailExecutorConfig;
import com.mii.blog.security.LoginAttempts;
import com.mii.blog.security.RateLimiter;
import com.mii.blog.security.TokenService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Resets a forgotten password. Callers validate the input first. */
@Service
public class PasswordResetService {

  private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

  private final VerificationTokenService tokens;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final TokenService signIns;
  private final ApplicationEventPublisher events;
  private final TransactionTemplate transaction;
  private final TaskExecutor background;
  private final RateLimiter limiter;
  private final LoginAttempts attempts;

  PasswordResetService(
      VerificationTokenService tokens,
      UserRepository users,
      PasswordEncoder passwords,
      TokenService signIns,
      ApplicationEventPublisher events,
      TransactionTemplate transaction,
      @Qualifier(MailExecutorConfig.MAIL_EXECUTOR) TaskExecutor background,
      RateLimiter limiter,
      LoginAttempts attempts) {
    this.limiter = limiter;
    this.attempts = attempts;
    this.tokens = tokens;
    this.users = users;
    this.passwords = passwords;
    this.signIns = signIns;
    this.events = events;
    this.transaction = transaction;
    this.background = background;
  }

  /**
   * Mails a reset link if an active account has this address. Everything that depends on the
   * account happens in the background, so the caller's answer takes the same time either way.
   */
  public void requestReset(String email) {
    // Counted whether or not the address is registered, so the 429 tells nothing.
    limiter.checkEmail(User.normalize(email));
    background.execute(() -> {
      try {
        transaction.executeWithoutResult(status -> mailLink(email));
      } catch (RuntimeException e) {
        // Database messages can quote values, so only the type is logged.
        log.error("Could not prepare a password reset: {}", e.getClass().getSimpleName());
      }
    });
  }

  /**
   * Sets a new password and ends every sign-in of the account. The link proves access to the
   * mailbox, so the email counts as verified too.
   */
  @Transactional
  public void reset(String token, String password) {
    UUID userId = tokens.consume(token, TokenType.PASSWORD_RESET);
    User user = users.findById(userId).orElseThrow();
    if (!user.isEnabled()) {
      throw new InvalidTokenException();
    }
    user.changePassword(passwords.encode(password));
    user.setEmailVerified(true);
    signIns.revokeAll(userId);
    attempts.clear(userId);
  }

  private void mailLink(String email) {
    users
        .findByEmail(User.normalize(email))
        .filter(User::isEnabled)
        .ifPresent(user -> {
          String token = tokens.issue(user.getId(), TokenType.PASSWORD_RESET);
          events.publishEvent(new PasswordResetMailRequested(user.getId(), user.getEmail(), token));
        });
  }
}
