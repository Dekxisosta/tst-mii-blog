package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class AuthenticationTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private AuthenticationManager authentication;
  @Autowired private UserRepository users;
  @MockitoSpyBean private PasswordEncoder passwords;

  @ParameterizedTest
  @ValueSource(strings = {"login_name", "LOGIN_Name", "login@example.com", "Login@Example.com"})
  void acceptsUsernameOrEmailInAnyCase(String login) {
    create("login_name", "login@example.com", true, true);

    AccountPrincipal principal = (AccountPrincipal) signIn(login, PASSWORD).getPrincipal();

    assertThat(principal.getUsername()).isEqualTo("login_name");
    assertThat(principal.getPassword()).isNull();
    assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_USER");
  }

  @Test
  void answersAlikeForAnUnknownUserAndAWrongPassword() {
    create("known_user", "known@example.com", true, true);
    clearInvocations(passwords);

    assertBadCredentials("known_user", "wrong horse battery");
    verify(passwords).matches(any(), argThat(hash -> hash.startsWith("{bcrypt}$2a$12$")));

    clearInvocations(passwords);
    assertBadCredentials("unknown_user", PASSWORD);
    // The same costly comparison runs, so both take about as long.
    verify(passwords).matches(any(), argThat(hash -> hash.startsWith("{bcrypt}$2a$12$")));
    assertBadCredentials("nul\0name", PASSWORD);
  }

  @Test
  void doesNotAcceptAPasswordThatOnlyStartsRight() {
    String longest = "x".repeat(72);
    users.saveAndFlush(
        verified(new User("long_pw", "long@example.com", passwords.encode(longest))));

    assertBadCredentials("long_pw", longest + "y");
  }

  @Test
  void revealsTheAccountStateOnlyAfterTheRightPassword() {
    create("off_user", "off@example.com", true, false);
    create("new_user", "new@example.com", false, true);

    assertBadCredentials("off_user", "wrong horse battery");
    assertBadCredentials("new_user", "wrong horse battery");
    assertThatThrownBy(() -> signIn("off_user", PASSWORD)).isInstanceOf(DisabledException.class);
    assertThatThrownBy(() -> signIn("new_user", PASSWORD))
        .isInstanceOf(EmailNotVerifiedException.class);
  }

  private void assertBadCredentials(String login, String password) {
    assertThatThrownBy(() -> signIn(login, password)).isInstanceOf(BadCredentialsException.class);
  }

  private Authentication signIn(String login, String password) {
    return authentication.authenticate(
        UsernamePasswordAuthenticationToken.unauthenticated(login, password));
  }

  private void create(String username, String email, boolean verified, boolean enabled) {
    User user = new User(username, email, passwords.encode(PASSWORD));
    user.setEmailVerified(verified);
    user.setEnabled(enabled);
    users.saveAndFlush(user);
  }

  private static User verified(User user) {
    user.setEmailVerified(true);
    return user;
  }
}
