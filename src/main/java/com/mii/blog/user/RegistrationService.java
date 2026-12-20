package com.mii.blog.user;

import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates accounts. Callers validate the request first. */
@Service
public class RegistrationService {

  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final VerificationTokenService tokens;
  private final ApplicationEventPublisher events;

  RegistrationService(
      UserRepository users,
      PasswordEncoder passwords,
      VerificationTokenService tokens,
      ApplicationEventPublisher events) {
    this.users = users;
    this.passwords = passwords;
    this.tokens = tokens;
    this.events = events;
  }

  @Transactional
  public User register(RegisterRequest request) {
    if (users.existsByUsername(User.normalize(request.username()))) {
      throw new UsernameTakenException();
    }
    if (users.existsByEmail(User.normalize(request.email()))) {
      throw new EmailTakenException();
    }
    User user = new User(request.username(), request.email(), passwords.encode(request.password()));
    try {
      users.saveAndFlush(user);
    } catch (DataIntegrityViolationException e) {
      // Another registration took the name between the checks above and this insert.
      throw conflict(e);
    }
    String token = tokens.issue(user.getId(), TokenType.EMAIL);
    events.publishEvent(new VerificationMailRequested(user.getId(), user.getEmail(), token));
    return user;
  }

  @Transactional
  public void verifyEmail(String token) {
    UUID userId = tokens.consume(token, TokenType.EMAIL);
    users.findById(userId).orElseThrow().setEmailVerified(true);
  }

  private static RuntimeException conflict(DataIntegrityViolationException e) {
    if (e.getCause() instanceof ConstraintViolationException violation) {
      if ("uq_users_username".equals(violation.getConstraintName())) {
        return new UsernameTakenException();
      }
      if ("uq_users_email".equals(violation.getConstraintName())) {
        return new EmailTakenException();
      }
    }
    return e;
  }
}
