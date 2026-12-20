package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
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
class ProfilePageTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";
  private static final String PAYLOAD = "</textarea><script>alert(1)</script>";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void showsTheAccountWithItsFormFilledIn() throws Exception {
    user("profile_page");

    mvc.perform(get("/profile").session(session("profile_page")))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("profile_page@example.com")))
        .andExpect(content().string(containsString("value=\"profile_page\"")));
  }

  @Test
  void savesAndRedirects() throws Exception {
    User user = user("profile_save");

    save(session("profile_save"), "Ada", "Writes about engines.")
        .andExpect(redirectedUrl("/profile"))
        .andExpect(flash().attribute("successMessage", "Profile saved."));

    assertThat(users.findById(user.getId()).orElseThrow())
        .returns("Ada", User::getDisplayName)
        .returns("Writes about engines.", User::getBio);
  }

  @Test
  void keepsTheInputAndShowsFieldErrors() throws Exception {
    user("profile_error");

    save(session("profile_error"), "", "b".repeat(501))
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("profileForm", "displayName", "bio"))
        .andExpect(content().string(containsString("must be at most 500 characters")))
        .andExpect(content().string(containsString("profile_error@example.com")));
  }

  @Test
  void escapesTheDisplayNameAndBio() throws Exception {
    user("profile_xss");
    MockHttpSession session = session("profile_xss");
    save(session, "\"><script>alert(2)</script>", PAYLOAD);

    mvc.perform(get("/profile").session(session))
        .andExpect(content().string(containsString("&lt;/textarea&gt;&lt;script&gt;alert(1)")))
        .andExpect(content().string(containsString("&quot;&gt;&lt;script&gt;alert(2)")))
        .andExpect(content().string(not(containsString("<script>alert"))));
  }

  @Test
  void requiresACsrfToken() throws Exception {
    User user = user("profile_csrf");

    mvc.perform(post("/profile").session(session("profile_csrf")).param("displayName", "Changed"))
        .andExpect(status().isForbidden());

    assertThat(users.findById(user.getId()).orElseThrow().getDisplayName())
        .isEqualTo("profile_csrf");
  }

  @Test
  void sendsStrangersToTheLoginPage() throws Exception {
    mvc.perform(get("/profile")).andExpect(redirectedUrl("/login"));
    mvc.perform(post("/profile").param("displayName", "x").with(csrf()))
        .andExpect(redirectedUrl("/login"));
  }

  private ResultActions save(MockHttpSession session, String displayName, String bio)
      throws Exception {
    return mvc.perform(
        post("/profile")
            .session(session)
            .param("displayName", displayName)
            .param("bio", bio)
            .with(csrf()));
  }

  private MockHttpSession session(String login) throws Exception {
    return (MockHttpSession)
        mvc.perform(post("/login").param("login", login).param("password", PASSWORD).with(csrf()))
            .andReturn()
            .getRequest()
            .getSession(false);
  }

  private User user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(true);
    return users.saveAndFlush(user);
  }
}
