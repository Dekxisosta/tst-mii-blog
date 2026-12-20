package com.mii.blog.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** The account pages do not exist yet, so an allowed page answers 404. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebSecurityTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @ParameterizedTest
  @ValueSource(strings = {"web_form", "web_form@example.com"})
  void signsInWithUsernameOrEmail(String login) throws Exception {
    user("web_form", Role.USER, true, true);

    signIn(login, PASSWORD)
        .andExpect(redirectedUrl("/"))
        .andExpect(authenticated().withUsername("web_form"));
  }

  @ParameterizedTest
  @CsvSource({
    "web_ok, wrong horse battery, /login?error",
    "web_nobody, correct horse battery, /login?error",
    "web_off, wrong horse battery, /login?error",
    "web_off, correct horse battery, /login?error=disabled",
    "web_new, correct horse battery, /login?error=unverified"
  })
  void refusesSignIn(String login, String password, String target) throws Exception {
    user("web_ok", Role.USER, true, true);
    user("web_off", Role.USER, true, false);
    user("web_new", Role.USER, false, true);

    signIn(login, password).andExpect(redirectedUrl(target)).andExpect(unauthenticated());
  }

  @Test
  void requiresACsrfTokenToSignInAndOut() throws Exception {
    mvc.perform(post("/login").param("login", "a").param("password", "b"))
        .andExpect(status().isForbidden());
    mvc.perform(post("/logout")).andExpect(status().isForbidden());
    mvc.perform(post("/logout").with(csrf())).andExpect(redirectedUrl("/login?logout"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"/", "/posts/hello", "/register", "/verify-email", "/forgot-password"})
  void leavesPublicPagesOpen(String path) throws Exception {
    mvc.perform(get(path)).andExpect(status().isNotFound());
  }

  @ParameterizedTest
  @ValueSource(strings = {"/profile", "/admin/users", "/actuator/metrics", "/actuator"})
  void sendsStrangersToTheLoginPage(String path) throws Exception {
    mvc.perform(get(path)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void keepsAdminPagesAndActuatorForAdmins() throws Exception {
    user("web_reader", Role.EDITOR, true, true);
    user("web_admin", Role.ADMIN, true, true);
    MockHttpSession editor = session("web_reader");
    MockHttpSession admin = session("web_admin");

    mvc.perform(get("/profile").session(editor)).andExpect(status().isNotFound());
    mvc.perform(get("/admin/users").session(editor)).andExpect(status().isForbidden());
    mvc.perform(get("/actuator/metrics").session(editor)).andExpect(status().isForbidden());
    mvc.perform(get("/admin/users").session(admin)).andExpect(status().isNotFound());
    mvc.perform(get("/actuator/metrics").session(admin)).andExpect(status().isOk());
  }

  @Test
  void letsAnyoneSeeHealth() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  @Test
  void appliesRoleChangesAndDeactivationToOpenSessions() throws Exception {
    User user = user("web_change", Role.ADMIN, true, true);
    MockHttpSession session = session("web_change");

    user.setRole(Role.USER);
    users.saveAndFlush(user);
    mvc.perform(get("/admin/users").session(session)).andExpect(status().isForbidden());

    user.setEnabled(false);
    users.saveAndFlush(user);
    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void endsSessionsFromBeforeAPasswordChange() throws Exception {
    User user = user("web_pw", Role.USER, true, true);
    MockHttpSession session = session("web_pw");

    user.changePassword(passwords.encode("another horse battery"));
    users.saveAndFlush(user);

    mvc.perform(get("/profile").session(session)).andExpect(redirectedUrl("/login"));
  }

  @Test
  void ignoresTheSessionOnTheApi() throws Exception {
    user("web_apionly", Role.USER, true, true);

    mvc.perform(get("/api/v1/users/me").session(session("web_apionly")))
        .andExpect(status().isUnauthorized());
  }

  private MockHttpSession session(String login) throws Exception {
    return (MockHttpSession) signIn(login, PASSWORD).andReturn().getRequest().getSession(false);
  }

  private ResultActions signIn(String login, String password) throws Exception {
    return mvc.perform(
        post("/login").param("login", login).param("password", password).with(csrf()));
  }

  private User user(String name, Role role, boolean verified, boolean enabled) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setRole(role);
    user.setEmailVerified(verified);
    user.setEnabled(enabled);
    return users.saveAndFlush(user);
  }
}
