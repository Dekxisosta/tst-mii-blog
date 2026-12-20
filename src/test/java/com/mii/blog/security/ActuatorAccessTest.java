package com.mii.blog.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Operational endpoints are for administrators only, and health tells only its status. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ActuatorAccessTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @ParameterizedTest
  @ValueSource(
      strings = {
        "/actuator",
        "/actuator/info",
        "/actuator/metrics",
        "/actuator/prometheus",
        "/actuator/env",
        "/actuator/beans",
        "/actuator/loggers",
        "/actuator/heapdump",
        "/actuator/threaddump"
      })
  void sendsStrangersAwayFromEveryActuatorEndpoint(String path) throws Exception {
    mvc.perform(get(path)).andExpect(redirectedUrl("/login"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/prometheus", "/actuator/env"})
  void refusesSignedInUsersWhoAreNotAdmins(String path) throws Exception {
    user("act_user");
    MockHttpSession session = signIn("act_user");

    mvc.perform(get(path).session(session)).andExpect(status().isForbidden());
  }

  @ParameterizedTest
  @ValueSource(strings = {"/actuator/health", "/actuator/health/liveness"})
  void saysNothingBeyondTheStatusToAnyone(String path) throws Exception {
    mvc.perform(get(path))
        .andExpect(jsonPath("$.components").doesNotExist())
        .andExpect(jsonPath("$.details").doesNotExist());
  }

  private MockHttpSession signIn(String login) throws Exception {
    return (MockHttpSession)
        mvc.perform(post("/login").param("login", login).param("password", PASSWORD).with(csrf()))
            .andReturn()
            .getRequest()
            .getSession(false);
  }

  private void user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(Role.USER);
    user.setEmailVerified(true);
    users.saveAndFlush(user);
  }
}
