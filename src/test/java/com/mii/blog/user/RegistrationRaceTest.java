package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

class RegistrationRaceTest {

  private final UserRepository users = mock(UserRepository.class);
  private final RegistrationService service =
      new RegistrationService(
          users,
          mock(PasswordEncoder.class),
          mock(VerificationTokenService.class),
          mock(ApplicationEventPublisher.class));

  @ParameterizedTest
  @CsvSource({"uq_users_username, username-taken", "uq_users_email, email-taken"})
  void reportsAnInsertThatLosesTheRaceAsAConflict(String constraint, String slug) {
    when(users.saveAndFlush(any()))
        .thenThrow(
            new DataIntegrityViolationException(
                "duplicate",
                new ConstraintViolationException("duplicate", new SQLException(), constraint)));

    assertThatThrownBy(() ->
            service.register(
                new RegisterRequest("racer", "racer@example.com", "correct horse battery")))
        .hasFieldOrPropertyWithValue("slug", slug);
  }
}
