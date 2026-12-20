package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.PasswordResetService;
import com.mii.blog.user.TokenType;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import com.mii.blog.user.VerificationTokenService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: the counter has to be committed to hold. */
@SpringBootTest
@AutoConfigureMockMvc
class LockoutTest extends PostgresTest {

  private static final String RIGHT = "correct horse battery";
  private static final String WRONG = "wrong horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @Autowired private VerificationTokenService tokens;
  @Autowired private PasswordResetService reset;
  @Autowired private LoginAttempts attempts;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void locksAfterFiveFailuresEvenForTheRightPassword() throws Exception {
    User user = user();
    fail(user.getUsername(), 4);
    // The email counts towards the same lockout.
    fail(user.getEmail().toUpperCase(), 1);

    locked(login(user.getUsername(), RIGHT));
    webLogin(user.getUsername(), RIGHT)
        .andExpect(redirectedUrl("/login?error=locked"))
        .andExpect(header().exists("Retry-After"));
  }

  @Test
  void answersTheSameForAnUnknownAccount() throws Exception {
    String name = "ghost_" + UUID.randomUUID().toString().substring(0, 8);
    fail(name, 5);

    locked(login(name, RIGHT));
    webLogin(name, RIGHT).andExpect(redirectedUrl("/login?error=locked"));
  }

  @Test
  void startsOverAfterASuccessOrWhenTheLockHasPassed() throws Exception {
    User user = user();
    fail(user.getUsername(), 4);
    login(user.getUsername(), RIGHT).andExpect(status().isOk());
    fail(user.getUsername(), 5);
    locked(login(user.getUsername(), RIGHT));

    jdbc.update("update login_attempts set locked_until = now() - interval '1 second'");

    fail(user.getUsername(), 4);
    login(user.getUsername(), RIGHT).andExpect(status().isOk());
  }

  @Test
  void isLiftedByAPasswordReset() throws Exception {
    User user = user();
    fail(user.getUsername(), 5);

    reset.reset(tokens.issue(user.getId(), TokenType.PASSWORD_RESET), "another horse battery");

    login(user.getUsername(), "another horse battery").andExpect(status().isOk());
  }

  @Test
  void letsOnlyFiveOfManyParallelAttemptsThrough() throws Exception {
    String key = LoginAttempts.key(java.util.Optional.empty(), UUID.randomUUID().toString());
    int parallel = 20;
    CyclicBarrier start = new CyclicBarrier(parallel);
    List<Future<Boolean>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newFixedThreadPool(parallel)) {
      for (int i = 0; i < parallel; i++) {
        results.add(
            executor.submit(() -> {
              start.await();
              try {
                attempts.count(key);
                return true;
              } catch (AccountLockedException e) {
                return false;
              }
            }));
      }
    }
    int allowed = 0;
    for (Future<Boolean> result : results) {
      allowed += result.get() ? 1 : 0;
    }

    assertThat(allowed).isEqualTo(5);
  }

  private void fail(String login, int times) throws Exception {
    for (int i = 0; i < times; i++) {
      login(login, WRONG).andExpect(status().isUnauthorized());
    }
  }

  private static void locked(ResultActions result) throws Exception {
    result
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:account-locked"));
  }

  private ResultActions login(String login, String password) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, password)));
  }

  private ResultActions webLogin(String login, String password) throws Exception {
    return mvc.perform(
        post("/login").param("login", login).param("password", password).with(csrf()));
  }

  private User user() {
    String name = "lock_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode(RIGHT));
    user.setEmailVerified(true);
    return users.save(user);
  }
}
