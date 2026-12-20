package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VerifyEmailTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private VerificationTokenService tokens;

  @Test
  void verifiesTheEmailOnce() throws Exception {
    User user = users.saveAndFlush(new User("verify_me", "verify.me@example.com", "hash"));
    String token = tokens.issue(user.getId(), TokenType.EMAIL);

    verifyEmail(token).andExpect(status().isNoContent());

    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
    verifyEmail(token)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-token"));
  }

  @Test
  void rejectsABlankToken() throws Exception {
    verifyEmail("")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"));
  }

  private ResultActions verifyEmail(String token) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/verify-email")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"token\":\"" + token + "\"}"));
  }
}
