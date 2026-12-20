package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VerifyEmailPageTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private VerificationTokenService tokens;

  @Test
  void openingTheLinkShowsTheButtonAndKeepsTheToken() throws Exception {
    User user = user("verify_get");
    String token = tokens.issue(user.getId(), TokenType.EMAIL);

    mvc.perform(get("/verify-email").param("token", token))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("value=\"" + token + "\"")))
        .andExpect(content().string(containsString("name=\"_csrf\"")))
        .andExpect(header().string("Cache-Control", containsString("no-store")))
        .andExpect(header().string("Referrer-Policy", "no-referrer"));
    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isFalse();
  }

  @Test
  void confirmsOnPostAndOnlyOnce() throws Exception {
    User user = user("verify_post");
    String token = tokens.issue(user.getId(), TokenType.EMAIL);

    mvc.perform(post("/verify-email").param("token", token).with(csrf()))
        .andExpect(redirectedUrl("/verify-email/result?verified=true"));
    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
    mvc.perform(post("/verify-email").param("token", token).with(csrf()))
        .andExpect(redirectedUrl("/verify-email/result?verified=false"));
  }

  @Test
  void showsTheResult() throws Exception {
    mvc.perform(get("/verify-email/result?verified=true"))
        .andExpect(content().string(containsString("Email confirmed")));
    mvc.perform(get("/verify-email/result"))
        .andExpect(content().string(containsString("Link not valid")));
  }

  @Test
  void treatsAMissingTokenAsAnInvalidLink() throws Exception {
    mvc.perform(get("/verify-email"))
        .andExpect(redirectedUrl("/verify-email/result?verified=false"));
  }

  @Test
  void escapesTheToken() throws Exception {
    mvc.perform(get("/verify-email").param("token", "\"><script>alert(1)</script>"))
        .andExpect(content().string(not(containsString("<script>alert"))));
  }

  @Test
  void requiresACsrfToken() throws Exception {
    User user = user("verify_csrf");
    String token = tokens.issue(user.getId(), TokenType.EMAIL);

    mvc.perform(post("/verify-email").param("token", token)).andExpect(status().isForbidden());
    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isFalse();
  }

  private User user(String name) {
    return users.saveAndFlush(new User(name, name + "@example.com", "hash"));
  }
}
