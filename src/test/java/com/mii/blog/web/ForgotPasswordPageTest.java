package com.mii.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import com.mii.blog.user.User;
import com.mii.blog.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: the link is prepared on another thread, which must see the account. */
@SpringBootTest
@AutoConfigureMockMvc
class ForgotPasswordPageTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @MockitoBean private JavaMailSender mail;

  @Test
  void showsTheFormAndTheSentPage() throws Exception {
    mvc.perform(get("/forgot-password"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("action=\"/forgot-password\"")))
        .andExpect(content().string(containsString("name=\"_csrf\"")));
    mvc.perform(get("/forgot-password/sent"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("30 minutes")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"forgot.known@example.com", "forgot.unknown@example.com"})
  void answersKnownAndUnknownEmailsAlike(String email) throws Exception {
    if (!users.existsByUsername("forgot_known")) {
      users.save(new User("forgot_known", "forgot.known@example.com", "hash"));
    }

    send(email).andExpect(redirectedUrl("/forgot-password/sent"));
  }

  @Test
  void mailsTheLinkToAnAccount() throws Exception {
    users.save(new User("forgot_mail", "forgot.mail@example.com", "hash"));

    send("forgot.mail@example.com");

    verify(mail, timeout(10_000)).send(any(SimpleMailMessage.class));
  }

  @Test
  void showsAnInvalidAddressOnItsField() throws Exception {
    send("not-an-email")
        .andExpect(status().isOk())
        .andExpect(model().attributeHasFieldErrors("forgotPasswordForm", "email"));
  }

  @Test
  void requiresACsrfToken() throws Exception {
    mvc.perform(post("/forgot-password").param("email", "a@example.com"))
        .andExpect(status().isForbidden());
  }

  private ResultActions send(String email) throws Exception {
    return mvc.perform(post("/forgot-password").param("email", email).with(csrf()));
  }
}
