package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

/** The session cookie of the web pages: a new id at sign-in, and gone at sign-out. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebSessionTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void givesTheSessionANewIdAtSignIn() throws Exception {
    user("sess_new");
    MockHttpSession before = new MockHttpSession();
    String idBefore = before.getId();

    MvcResult result =
        mvc.perform(login("sess_new", PASSWORD).session(before).with(presentedSession(idBefore)))
            .andExpect(authenticated().withUsername("sess_new"))
            .andReturn();

    HttpSession after = result.getRequest().getSession(false);
    assertThat(after).isNotNull();
    assertThat(after.getId()).isNotEqualTo(idBefore);
  }

  @Test
  void refusesASignInOrSignOutWithAForgedCsrfToken() throws Exception {
    user("sess_csrf");
    MockHttpSession session =
        (MockHttpSession)
            mvc.perform(login("sess_csrf", PASSWORD)).andReturn().getRequest().getSession(false);

    mvc.perform(
            post("/login")
                .param("login", "sess_csrf")
                .param("password", PASSWORD)
                .param("_csrf", "forged-value"))
        .andExpect(status().isForbidden());
    mvc.perform(post("/logout").session(session).param("_csrf", "forged-value"))
        .andExpect(status().isForbidden());
    // The session survived the forged sign-out.
    mvc.perform(get("/profile").session(session)).andExpect(status().isNotFound());
  }

  @Test
  void endsTheSessionAtSignOut() throws Exception {
    user("sess_out");
    MockHttpSession session =
        (MockHttpSession)
            mvc.perform(login("sess_out", PASSWORD)).andReturn().getRequest().getSession(false);
    // The account pages are not built yet, so a signed-in visitor gets 404 and a stranger a
    // redirect to the sign-in page.
    mvc.perform(get("/profile").session(session)).andExpect(status().isNotFound());

    mvc.perform(post("/logout").session(session).with(csrf()))
        .andExpect(redirectedUrl("/login?logout"));

    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  /**
   * A browser presents its session cookie, which makes that id the requested one. Only then does
   * Spring Security rotate the id at sign-in, so the mock has to say the same.
   */
  private static RequestPostProcessor presentedSession(String id) {
    return request -> {
      request.setRequestedSessionId(id);
      return request;
    };
  }

  private MockHttpServletRequestBuilder login(String login, String password) {
    return post("/login").param("login", login).param("password", password).with(csrf());
  }

  private void user(String name) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(true);
    users.saveAndFlush(user);
  }
}
