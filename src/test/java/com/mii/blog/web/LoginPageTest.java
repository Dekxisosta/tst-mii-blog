package com.mii.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LoginPageTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void showsTheFormWithoutAMessage() throws Exception {
    mvc.perform(get("/login"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("action=\"/login\"")))
        .andExpect(content().string(containsString("name=\"_csrf\"")))
        .andExpect(content().string(not(containsString("class=\"alert"))));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "/login?error | Wrong email, username or password.",
        "/login?error=unverified | Confirm your email address first",
        "/login?error=disabled | This account is deactivated.",
        "/login?error=locked | This account is locked for a while",
        "/login?error=limited | Too many attempts.",
        "/login?error=%3Cscript%3E | Wrong email, username or password.",
        "/login?logout | You are logged out."
      })
  void explainsWhatHappened(String address, String message) throws Exception {
    mvc.perform(get(java.net.URI.create(address)))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(message)))
        .andExpect(content().string(not(containsString("<script>"))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/login", "/register"})
  void sendsSignedInUsersToTheirProfile(String path) throws Exception {
    users.saveAndFlush(user("login_again"));
    MockHttpSession session =
        (MockHttpSession)
            mvc.perform(
                    post("/login")
                        .param("login", "login_again")
                        .param("password", PASSWORD)
                        .with(csrf()))
                .andReturn()
                .getRequest()
                .getSession(false);

    mvc.perform(get(path).session(session)).andExpect(redirectedUrl("/profile"));
  }

  private User user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(true);
    return user;
  }
}
