package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Not transactional: the link is made on another thread. */
@SpringBootTest
@AutoConfigureMockMvc
class ForgotPasswordTest extends PostgresTest {

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @Autowired private PasswordResetService service;
  @MockitoBean private JavaMailSender mail;

  @Test
  void mailsALinkThatResetsThePassword() throws Exception {
    // Unverified: this is also the way out when a verification link has expired.
    User user = user(true);

    forgot(user.getEmail().toUpperCase()).andExpect(status().isAccepted());

    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mail, timeout(5000)).send(sent.capture());
    assertThat(sent.getValue().getTo()).containsExactly(user.getEmail());
    Matcher link =
        Pattern.compile("/reset-password\\?token=(\\S+)").matcher(sent.getValue().getText());
    assertThat(link.find()).isTrue();
    service.reset(link.group(1), "another horse battery");
    assertThat(users.findById(user.getId()).orElseThrow().isEmailVerified()).isTrue();
  }

  @Test
  void answersAlikeAndSendsNothingForUnknownOrDeactivated() throws Exception {
    User off = user(false);

    forgot(off.getEmail()).andExpect(status().isAccepted());
    forgot("nobody-" + UUID.randomUUID() + "@example.com").andExpect(status().isAccepted());

    verify(mail, after(1000).never()).send(any(SimpleMailMessage.class));
  }

  @Test
  void checksTheAddress() throws Exception {
    forgot("not-an-email").andExpect(status().isBadRequest());

    verify(mail, never()).send(any(SimpleMailMessage.class));
  }

  private ResultActions forgot(String email) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/forgot-password")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"" + email + "\"}"));
  }

  private User user(boolean enabled) {
    String name = "fg_" + UUID.randomUUID().toString().substring(0, 8);
    User user = new User(name, name + "@example.com", "hash");
    user.setEnabled(enabled);
    return users.save(user);
  }
}
