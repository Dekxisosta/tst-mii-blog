package com.mii.blog.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.security.AccountPrincipal;
import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.Role;
import com.mii.blog.user.User;
import com.mii.blog.user.UserAdminService;
import com.mii.blog.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminUserPageTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;

  @Test
  void listsAccountsForAnAdmin() throws Exception {
    // The database is shared, so the name has to sort onto the first page.
    user("000_list", Role.ADMIN);

    mvc.perform(get("/admin/users").session(session("000_list")))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("This is you")))
        .andExpect(content().string(containsString("name=\"_csrf\"")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "-1", "99999999999999999999", "", "999999"})
  void answersAnyPageNumber(String page) throws Exception {
    user("pageadmin_page", Role.ADMIN);

    mvc.perform(get("/admin/users").param("page", page).session(session("pageadmin_page")))
        .andExpect(status().isOk());
  }

  @Test
  void changesRoleAndStatusAndReturnsToTheSamePage() throws Exception {
    user("pageadmin_change", Role.ADMIN);
    User target = user("page_target", Role.USER);
    MockHttpSession session = session("pageadmin_change");

    change(session, target.getId(), "role", "EDITOR")
        .andExpect(redirectedUrl("/admin/users?page=2"))
        .andExpect(flash().attribute("successMessage", "Changes saved."));
    change(session, target.getId(), "enabled", "false")
        .andExpect(redirectedUrl("/admin/users?page=2"));

    assertThat(users.findById(target.getId()).orElseThrow())
        .returns(Role.EDITOR, User::getRole)
        .returns(false, User::isEnabled);
  }

  @Test
  void explainsWhyTheOwnAccountCannotChange() throws Exception {
    User own = user("pageadmin_own", Role.ADMIN);

    change(session("pageadmin_own"), own.getId(), "enabled", "false")
        .andExpect(redirectedUrl("/admin/users?page=2"))
        .andExpect(flash().attributeExists("errorMessage"));

    assertThat(users.findById(own.getId()).orElseThrow().isEnabled()).isTrue();
  }

  @Test
  void explainsAnUnknownUser() throws Exception {
    user("pageadmin_unknown", Role.ADMIN);

    change(session("pageadmin_unknown"), UUID.randomUUID(), "enabled", "false")
        .andExpect(flash().attribute("errorMessage", "There is no such user."));
  }

  @Test
  void explainsThatTheAdminRoleWasJustTakenAway() {
    // The URL rule refuses a demoted admin first. This is a change made between that and the
    // service, which a request cannot time, so the controller is called directly.
    UserAdminService refusing = mock(UserAdminService.class);
    when(refusing.change(any(), any(), any(), any()))
        .thenThrow(new AccessDeniedException("No longer an admin"));
    RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    String view =
        new AdminUserPageController(refusing)
            .change(mock(AccountPrincipal.class), UUID.randomUUID(), null, false, "0", redirect);

    assertThat(view).isEqualTo("redirect:/profile");
    assertThat(redirect.getFlashAttributes().get("errorMessage"))
        .isEqualTo("You are no longer an administrator.");
  }

  @Test
  void refusesAnEditor() throws Exception {
    user("page_editor", Role.EDITOR);
    User target = user("page_safe", Role.USER);
    MockHttpSession session = session("page_editor");

    mvc.perform(get("/admin/users").session(session)).andExpect(status().isForbidden());
    change(session, target.getId(), "role", "ADMIN").andExpect(status().isForbidden());

    assertThat(users.findById(target.getId()).orElseThrow().getRole()).isEqualTo(Role.USER);
  }

  @Test
  void sendsStrangersToTheLoginPage() throws Exception {
    mvc.perform(get("/admin/users")).andExpect(redirectedUrl("/login"));
    mvc.perform(post("/admin/users/" + UUID.randomUUID()).param("enabled", "false").with(csrf()))
        .andExpect(redirectedUrl("/login"));
  }

  @Test
  void requiresACsrfToken() throws Exception {
    user("pageadmin_csrf", Role.ADMIN);
    User target = user("page_csrftarget", Role.USER);

    mvc.perform(
            post("/admin/users/" + target.getId())
                .param("enabled", "false")
                .session(session("pageadmin_csrf")))
        .andExpect(status().isForbidden());

    assertThat(users.findById(target.getId()).orElseThrow().isEnabled()).isTrue();
  }

  @Test
  void escapesDisplayNames() throws Exception {
    user("pageadmin_xss", Role.ADMIN);
    User target = user("001_xss", Role.USER);
    target.setDisplayName("<script>alert(1)</script>");
    users.saveAndFlush(target);

    mvc.perform(get("/admin/users").session(session("pageadmin_xss")))
        .andExpect(content().string(containsString("&lt;script&gt;alert(1)")))
        .andExpect(content().string(not(containsString("<script>alert"))));
  }

  private ResultActions change(MockHttpSession session, UUID id, String name, String value)
      throws Exception {
    return mvc.perform(
        post("/admin/users/{id}?page=2", id).param(name, value).session(session).with(csrf()));
  }

  private MockHttpSession session(String login) throws Exception {
    return (MockHttpSession)
        mvc.perform(post("/login").param("login", login).param("password", PASSWORD).with(csrf()))
            .andReturn()
            .getRequest()
            .getSession(false);
  }

  private User user(String name, Role role) {
    User user = new User(name, name + "@example.com", passwords.encode(PASSWORD));
    user.setEmailVerified(true);
    user.setRole(role);
    return users.saveAndFlush(user);
  }
}
