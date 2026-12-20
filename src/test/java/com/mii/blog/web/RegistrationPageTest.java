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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RegistrationPageTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordEncoder passwords;
  @MockitoBean private JavaMailSender mail;

  @Test
  void showsTheForm() throws Exception {
    mvc.perform(get("/register"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("action=\"/register\"")))
        .andExpect(content().string(containsString("name=\"_csrf\"")));
  }

  @Test
  void createsTheAccountAndAsksToCheckTheMail() throws Exception {
    register("page_new", "page.new@example.com", PASSWORD)
        .andExpect(redirectedUrl("/register/check-email"))
        .andExpect(flash().attribute("email", "page.new@example.com"));

    assertThat(users.existsByUsername("page_new")).isTrue();
    mvc.perform(get("/register/check-email").flashAttr("email", "page.new@example.com"))
        .andExpect(content().string(containsString("page.new@example.com")));
    // Without the flash attribute, as after a refresh, the page still works.
    mvc.perform(get("/register/check-email"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("We sent you a confirmation link.")));
  }

  @Test
  void showsInvalidFieldsWithoutEchoingThePassword() throws Exception {
    register("a", "not-an-email", "tooshortpw1")
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("registerForm", "username", "email", "password"))
        .andExpect(content().string(containsString("value=\"not-an-email\"")))
        .andExpect(content().string(not(containsString("tooshortpw1"))));
  }

  @Test
  void showsTakenNamesAsFieldErrors() throws Exception {
    users.saveAndFlush(
        new User("page_taken", "page.taken@example.com", passwords.encode(PASSWORD)));

    register("Page_Taken", "other@example.com", PASSWORD)
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("registerForm", "username"))
        .andExpect(content().string(containsString("This username is already taken.")));
    register("page_other", "page.taken@example.com", PASSWORD)
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("registerForm", "email"));
  }

  @Test
  void requiresACsrfToken() throws Exception {
    mvc.perform(
            post("/register")
                .param("username", "page_csrf")
                .param("email", "page.csrf@example.com")
                .param("password", PASSWORD))
        .andExpect(status().isForbidden());

    assertThat(users.existsByUsername("page_csrf")).isFalse();
  }

  private ResultActions register(String username, String email, String password) throws Exception {
    return mvc.perform(
        post("/register")
            .param("username", username)
            .param("email", email)
            .param("password", password)
            .with(csrf()));
  }
}
