package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.TokenType;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import com.mii.blog.user.VerificationTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResetPasswordPageTest extends PostgresTest {

  private static final String OLD = "correct horse battery";
  private static final String NEW = "another staple entirely";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private VerificationTokenService tokens;
  @Autowired private PasswordEncoder passwords;

  @Test
  void openingTheLinkShowsTheFormAndKeepsTheToken() throws Exception {
    String token = token(user("reset_get"));

    for (int i = 0; i < 2; i++) {
      mvc.perform(get("/reset-password").param("token", token))
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("value=\"" + token + "\"")))
          .andExpect(content().string(containsString("name=\"_csrf\"")))
          .andExpect(header().string("Cache-Control", containsString("no-store")))
          .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }
    reset(token, NEW).andExpect(redirectedUrl("/login"));
  }

  @Test
  void changesThePasswordOnceAndSaysSo() throws Exception {
    User user = user("reset_post");
    String token = token(user);

    reset(token, NEW)
        .andExpect(redirectedUrl("/login"))
        .andExpect(
            flash()
                .attribute("successMessage", "Your password is changed. Log in with the new one."));

    assertThat(passwords.matches(NEW, users.findById(user.getId()).orElseThrow().getPasswordHash()))
        .isTrue();
    reset(token, NEW)
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Request a new link")));
  }

  @Test
  void endsTheSessionSoThatTheMessageSurvives() throws Exception {
    String token = token(user("reset_signed_in"));
    MockHttpSession session =
        (MockHttpSession)
            mvc.perform(
                    post("/login")
                        .param("login", "reset_signed_in")
                        .param("password", OLD)
                        .with(csrf()))
                .andReturn()
                .getRequest()
                .getSession(false);

    mvc.perform(
            post("/reset-password")
                .session(session)
                .param("token", token)
                .param("password", NEW)
                .with(csrf()))
        .andExpect(redirectedUrl("/login"))
        .andExpect(flash().attributeExists("successMessage"));

    assertThat(session.isInvalid()).isTrue();
  }

  @Test
  void keepsTheTokenWhenThePasswordIsRefused() throws Exception {
    String token = token(user("reset_short"));

    reset(token, "tooshortpw1")
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("resetPasswordForm", "password"))
        .andExpect(content().string(containsString("value=\"" + token + "\"")))
        .andExpect(content().string(not(containsString("tooshortpw1"))));
    reset(token, NEW).andExpect(redirectedUrl("/login"));
  }

  @Test
  void showsTheInvalidStateForBadLinks() throws Exception {
    mvc.perform(get("/reset-password"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Request a new link")));
    for (String token : new String[] {"", "nonsense", "x".repeat(101)}) {
      reset(token, NEW)
          .andExpect(status().isOk())
          .andExpect(content().string(containsString("Request a new link")));
    }
  }

  @Test
  void requiresACsrfToken() throws Exception {
    mvc.perform(post("/reset-password").param("token", "a").param("password", NEW))
        .andExpect(status().isForbidden());
  }

  private ResultActions reset(String token, String password) throws Exception {
    return mvc.perform(
        post("/reset-password").param("token", token).param("password", password).with(csrf()));
  }

  private String token(User user) {
    return tokens.issue(user.getId(), TokenType.PASSWORD_RESET);
  }

  private User user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(OLD));
    user.setEmailVerified(true);
    return users.saveAndFlush(user);
  }
}
