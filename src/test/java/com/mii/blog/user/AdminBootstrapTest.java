package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminBootstrapTest {

  private static final Validator VALIDATOR =
      Validation.buildDefaultValidatorFactory().getValidator();

  private final UserRepository users = mock(UserRepository.class);
  private final PasswordEncoder passwords = mock(PasswordEncoder.class);

  @Test
  void createsAVerifiedAdmin() {
    when(passwords.encode("correct horse battery")).thenReturn("{bcrypt}hash");

    bootstrap("Root", "Root@Example.com", "correct horse battery").run(null);

    ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
    verify(users).save(saved.capture());
    assertThat(saved.getValue().getUsername()).isEqualTo("root");
    assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
    assertThat(saved.getValue().isEmailVerified()).isTrue();
    assertThat(saved.getValue().getPasswordHash()).isEqualTo("{bcrypt}hash");
  }

  @Test
  void doesNothingWhenUnsetOrAnAdminExists() {
    bootstrap("", "", "").run(null);
    when(users.existsByRole(Role.ADMIN)).thenReturn(true);
    bootstrap("root", "root@example.com", "correct horse battery").run(null);

    verify(users, never()).save(any());
  }

  @Test
  void failsOnBadSettingsWithoutRepeatingThem() {
    assertThatThrownBy(() -> bootstrap("root", "", "tooshort").run(null))
        .hasMessage("MII_BOOTSTRAP_ADMIN settings are not valid: email, password");
    verify(users, never()).save(any());
  }

  @Test
  void neverPromotesAnExistingAccount() {
    when(users.existsByUsername("root")).thenReturn(true);

    assertThatThrownBy(
            () -> bootstrap("root", "root@example.com", "correct horse battery").run(null))
        .isInstanceOf(IllegalStateException.class);
    verify(users, never()).save(any());
  }

  private AdminBootstrap bootstrap(String username, String email, String password) {
    return new AdminBootstrap(users, passwords, VALIDATOR, username, email, password);
  }
}
