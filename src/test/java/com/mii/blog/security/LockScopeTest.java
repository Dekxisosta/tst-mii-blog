package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The lock and the limits belong to one account or one address. Not transactional: the counters
 * must be committed to be seen by the next request.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LockScopeTest extends PostgresTest {

  private static final String RIGHT = "correct horse battery";
  private static final String WRONG = "wrong horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void retryAfterSaysHowLongTheLockLasts() throws Exception {
    User user = user();
    for (int i = 0; i < 5; i++) {
      login(user.getUsername(), WRONG);
    }

    long seconds =
        Long.parseLong(
            login(user.getUsername(), RIGHT)
                .andExpect(status().isTooManyRequests())
                .andReturn()
                .getResponse()
                .getHeader("Retry-After"));
    // The lock is fifteen minutes; the header is whole seconds, at least one.
    assertThat(seconds).isBetween(1L, 900L);
  }

  @Test
  void lockingOneAccountLeavesAnotherAlone() throws Exception {
    User locked = user();
    User other = user();
    for (int i = 0; i < 5; i++) {
      login(locked.getUsername(), WRONG);
    }

    login(locked.getUsername(), RIGHT).andExpect(status().isTooManyRequests());
    login(other.getUsername(), RIGHT).andExpect(status().isOk());
  }

  @Test
  void theWebFormLocksLikeTheApi() throws Exception {
    User user = user();
    for (int i = 0; i < 5; i++) {
      webLogin(user.getUsername(), WRONG).andExpect(redirectedUrl("/login?error"));
    }

    webLogin(user.getUsername(), RIGHT)
        .andExpect(redirectedUrl("/login?error=locked"))
        .andExpect(header().exists("Retry-After"));
  }

  @Test
  void aTestProfileDoesNotLimitOrdinaryTests() throws Exception {
    // The test profile raises the address limits, so a run of requests from the one address the
    // mock server uses is not cut off by a limit set in some other test.
    for (int i = 0; i < 15; i++) {
      login("nobody_" + UUID.randomUUID().toString().substring(0, 8), WRONG)
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-credentials"));
    }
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
    String name = "scope_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode(RIGHT));
    user.setEmailVerified(true);
    return users.saveAndFlush(user);
  }
}
