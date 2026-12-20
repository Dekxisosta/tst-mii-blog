package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: what matters is what each request commits. */
@SpringBootTest
@AutoConfigureMockMvc
class ResetPasswordTest extends PostgresTest {

  private static final String OLD = "correct horse battery";
  private static final String NEW = "another horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private VerificationTokenService tokens;
  @Autowired private PasswordResetService service;
  @Autowired private JdbcTemplate jdbc;
  @MockitoSpyBean private PasswordEncoder passwords;

  @Test
  void setsThePasswordAndVerifiesTheEmail() throws Exception {
    User user = user(false);
    String token = token(user);

    reset(token, NEW).andExpect(status().isNoContent());

    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
    login(user, OLD).andExpect(status().isUnauthorized());
    login(user, NEW).andExpect(status().isOk());
    reset(token, NEW)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-token"));
  }

  @Test
  void endsEverySignInMadeBefore() throws Exception {
    User user = user(true);
    String body = login(user, OLD).andReturn().getResponse().getContentAsString();
    MockHttpSession session = webSession(user, OLD);

    reset(token(user), NEW).andExpect(status().isNoContent());

    refresh(JsonPath.read(body, "$.refreshToken")).andExpect(status().isUnauthorized());
    mvc.perform(
            get("/api/v1/users/me")
                .header("Authorization", "Bearer " + JsonPath.read(body, "$.accessToken")))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void refusesAnApiLoginThatChecksTheOldPasswordDuringTheReset() throws Exception {
    User user = user(true);
    resetDuringTheNextPasswordCheck(token(user));

    login(user, OLD)
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-credentials"));
  }

  @Test
  void endsAWebSessionThatChecksTheOldPasswordDuringTheReset() throws Exception {
    User user = user(true);
    resetDuringTheNextPasswordCheck(token(user));

    MockHttpSession session = webSession(user, OLD);

    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void refusesAnExpiredTokenOrADeactivatedAccount() throws Exception {
    User expired = user(true);
    String old = token(expired);
    jdbc.update(
        "update verification_tokens set expires_at = now() - interval '1 second' where user_id = ?",
        expired.getId());
    reset(old, NEW).andExpect(status().isBadRequest());

    User off = user(true);
    String token = token(off);
    off.setEnabled(false);
    users.save(off);
    reset(token, NEW)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-token"));
  }

  @Test
  void checksTheNewPassword() throws Exception {
    reset("any", "tooshort")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("password"));
  }

  /** Lets the old password match, then resets before the login goes on. */
  private void resetDuringTheNextPasswordCheck(String token) {
    doAnswer(
            call -> {
              boolean matches = (boolean) call.callRealMethod();
              service.reset(token, NEW);
              return matches;
            })
        .when(passwords)
        .matches(any(), any());
  }

  private String token(User user) {
    return tokens.issue(user.getId(), TokenType.PASSWORD_RESET);
  }

  private ResultActions reset(String token, String password) throws Exception {
    return json("reset-password", "{\"token\":\"%s\",\"password\":\"%s\"}", token, password);
  }

  private ResultActions login(User user, String password) throws Exception {
    return json("login", "{\"login\":\"%s\",\"password\":\"%s\"}", user.getUsername(), password);
  }

  private ResultActions refresh(String token) throws Exception {
    return json("refresh", "{\"refreshToken\":\"%s\"}", token);
  }

  private ResultActions json(String endpoint, String body, Object... values) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/" + endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body.formatted(values)));
  }

  private MockHttpSession webSession(User user, String password) throws Exception {
    return (MockHttpSession)
        mvc.perform(
                post("/login")
                    .param("login", user.getUsername())
                    .param("password", password)
                    .with(csrf()))
            .andExpect(redirectedUrl("/"))
            .andReturn()
            .getRequest()
            .getSession(false);
  }

  private User user(boolean verified) {
    String name = "pw_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", passwords.encode(OLD));
    user.setEmailVerified(verified);
    return users.save(user);
  }
}
