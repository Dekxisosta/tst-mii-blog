package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * A stranger must not learn whether a name exists, whether a password fits a name, or whether an
 * account is deactivated or unverified. Only a correct password earns the other answers.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginAnswersTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";
  private static final String WRONG = "wrong horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void givesTheSameApiAnswerForAnUnknownNameAndAnyWrongPassword() throws Exception {
    user("ans_known", true, true);
    user("ans_off", true, false);
    user("ans_new", false, true);

    MvcResult unknown = apiLogin("ans_nobody", WRONG);
    assertThat(unknown.getResponse().getStatus()).isEqualTo(401);
    List<MvcResult> others =
        List.of(
            apiLogin("ans_known", WRONG),
            apiLogin("ans_off", WRONG),
            apiLogin("ans_new", WRONG),
            // A name that does not exist, with the right password, must look the same too.
            apiLogin("ans_nobody", PASSWORD));
    for (MvcResult other : others) {
      assertThat(other.getResponse().getStatus()).isEqualTo(401);
      assertThat(other.getResponse().getContentAsString())
          .isEqualTo(unknown.getResponse().getContentAsString());
      assertThat(other.getResponse().getHeader("WWW-Authenticate"))
          .isEqualTo(unknown.getResponse().getHeader("WWW-Authenticate"));
    }
  }

  @Test
  void givesTheSameWebAnswerForAnUnknownNameAndAnyWrongPassword() throws Exception {
    user("web_ans_known", true, true);
    user("web_ans_off", true, false);

    mvc.perform(webLogin("web_ans_nobody", WRONG)).andExpect(redirectedUrl("/login?error"));
    mvc.perform(webLogin("web_ans_known", WRONG)).andExpect(redirectedUrl("/login?error"));
    mvc.perform(webLogin("web_ans_off", WRONG)).andExpect(redirectedUrl("/login?error"));
  }

  @Test
  void startsNoBrowserSessionForAnApiSignIn() throws Exception {
    user("ans_ok", true, true);

    mvc.perform(apiLoginRequest("ans_ok", PASSWORD))
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist("Set-Cookie"));
  }

  private MvcResult apiLogin(String login, String password) throws Exception {
    return mvc.perform(apiLoginRequest(login, password)).andReturn();
  }

  private MockHttpServletRequestBuilder apiLoginRequest(String login, String password) {
    String body =
        """
        {"login":"%s","password":"%s"}\
        """
            .formatted(login, password);
    return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private MockHttpServletRequestBuilder webLogin(String login, String password) {
    return post("/login").param("login", login).param("password", password).with(csrf());
  }

  private void user(String name, boolean verified, boolean enabled) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(verified);
    user.setEnabled(enabled);
    users.saveAndFlush(user);
  }
}
