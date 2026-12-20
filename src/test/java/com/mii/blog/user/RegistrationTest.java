package com.mii.blog.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class RegistrationTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";

  @Autowired private MockMvc mvc;
  @Autowired private UserRepository users;
  @MockitoBean private JavaMailSender mail;

  @Test
  void createsAnUnverifiedAccountAndMailsTheLink() throws Exception {
    register("Reg_New", "Reg.New@Example.com", PASSWORD)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.username").value("reg_new"))
        .andExpect(jsonPath("$.email").value("reg.new@example.com"))
        .andExpect(jsonPath("$.role").value("USER"))
        .andExpect(jsonPath("$.emailVerified").value(false))
        .andExpect(jsonPath("$.createdAt").exists())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    assertThat(users.findByUsername("reg_new").orElseThrow().getPasswordHash())
        .startsWith("{bcrypt}$2a$12$");
    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mail, timeout(5000)).send(sent.capture());
    assertThat(sent.getValue().getText()).contains("/verify-email?token=");
  }

  @Test
  void sendsTheMailInTheBackground() throws Exception {
    CompletableFuture<String> sender = new CompletableFuture<>();
    doAnswer(
            call -> {
              sender.complete(Thread.currentThread().getName());
              return null;
            })
        .when(mail)
        .send(any(SimpleMailMessage.class));

    register("reg_async", "reg.async@example.com", PASSWORD).andExpect(status().isCreated());

    assertThat(sender.get(5, TimeUnit.SECONDS)).startsWith("mail-");
  }

  @Test
  void keepsTheAccountWhenTheMailCannotBeSent() throws Exception {
    doThrow(new MailSendException("down")).when(mail).send(any(SimpleMailMessage.class));

    register("reg_nomail", "reg.nomail@example.com", PASSWORD).andExpect(status().isCreated());

    verify(mail, timeout(5000)).send(any(SimpleMailMessage.class));
    assertThat(users.existsByUsername("reg_nomail")).isTrue();
  }

  @Test
  void refusesATakenUsernameOrEmailInAnyCase() throws Exception {
    register("reg_taken", "reg.taken@example.com", PASSWORD).andExpect(status().isCreated());
    // Let it arrive here, not in a later test that expects no mail.
    verify(mail, timeout(5000)).send(any(SimpleMailMessage.class));

    register("REG_TAKEN", "other@example.com", PASSWORD)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:username-taken"));
    register("reg_other", "REG.taken@example.com", PASSWORD)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:email-taken"));
  }

  @ParameterizedTest
  @CsvSource({
    "ab, a@example.com, correct horse battery, username",
    "bad name, a@example.com, correct horse battery, username",
    "abcdefghijklmnopqrstuvwxyz12345, a@example.com, correct horse battery, username",
    "fine_name, not-an-email, correct horse battery, email",
    "fine_name, a@example.com, elevenchars, password",
    "fine_name, a@example.com, "
        + "0123456789012345678901234567890123456789012345678901234567890123456789012, password",
    "fine_name, a@example.com, ééééééééééééééééééééééééééééééééééééé, password"
  })
  void rejectsInvalidInput(String username, String email, String password, String field)
      throws Exception {
    register(username, email, password)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
    verify(mail, never()).send(any(SimpleMailMessage.class));
  }

  @Test
  void refusesOtherApiRequestsWithoutSignIn() throws Exception {
    mvc.perform(get("/api/v1/auth/register")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
  }

  private ResultActions register(String username, String email, String password) throws Exception {
    String body =
        """
        {"username":"%s","email":"%s","password":"%s"}\
        """
            .formatted(username, email, password);
    return mvc.perform(
        post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
  }
}
