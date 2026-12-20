package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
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
class LogoutTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private TokenService service;
  @Autowired private UserRepository users;

  @Test
  void revokesTheCallersRefreshToken() throws Exception {
    Tokens mine = service.signIn(user("out_me"), 0);

    logout(mine.accessToken(), mine.refreshToken()).andExpect(status().isNoContent());

    assertThatThrownBy(() -> service.refresh(mine.refreshToken()))
        .isInstanceOf(InvalidRefreshTokenException.class);
  }

  @Test
  void leavesSomeoneElsesTokenAlone() throws Exception {
    Tokens mine = service.signIn(user("out_thief"), 0);
    Tokens theirs = service.signIn(user("out_victim"), 0);

    logout(mine.accessToken(), theirs.refreshToken()).andExpect(status().isNoContent());

    assertThat(service.refresh(theirs.refreshToken()).refreshToken()).isNotBlank();
  }

  @Test
  void requiresSignIn() throws Exception {
    mvc.perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"any\"}"))
        .andExpect(status().isUnauthorized());
  }

  private ResultActions logout(String accessToken, String refreshToken) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/logout")
            .header("Authorization", "Bearer " + accessToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
  }

  private java.util.UUID user(String name) {
    User user = new User(name, name + "@example.com", "hash");
    user.setEmailVerified(true);
    return users.saveAndFlush(user).getId();
  }
}
