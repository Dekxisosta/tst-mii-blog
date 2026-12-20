package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Runs the whole sign-in story at the levels the application ships with and checks that the log
 * holds no password, no token and no e-mail address. Not transactional: the verification mail is
 * sent after commit.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LogOutputTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";
  private static final Pattern VERIFY_TOKEN =
      Pattern.compile("verify-email\\?token=([A-Za-z0-9_-]+)");

  @Autowired private MockMvc mvc;
  @MockitoBean private JavaMailSender mail;

  private final ListAppender<ILoggingEvent> captured = new ListAppender<>();

  @BeforeEach
  void startCapturing() {
    captured.start();
    root().addAppender(captured);
  }

  @AfterEach
  void stopCapturing() {
    root().detachAppender(captured);
    captured.stop();
  }

  @Test
  void keepsPasswordsTokensAndAddressesOutOfTheLog() throws Exception {
    String name = "log_" + UUID.randomUUID().toString().substring(0, 8);
    String email = name + "@example.com";

    mvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"username\":\"%s\",\"email\":\"%s\",\"password\":\"%s\"}"
                        .formatted(name, email, PASSWORD)))
        .andExpect(status().isCreated());
    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    // The mail goes out on a background thread, so wait for it.
    verify(mail, timeout(5000)).send(sent.capture());
    String verifyToken = tokenIn(sent.getValue().getText());

    mvc.perform(apiLogin(email, "wrong horse battery")).andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/v1/auth/verify-email")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\"}".formatted(verifyToken)))
        .andExpect(status().isNoContent());
    String signIn =
        mvc.perform(apiLogin(email, PASSWORD))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String access = JsonPath.read(signIn, "$.accessToken");
    String refresh = JsonPath.read(signIn, "$.refreshToken");

    String rotated =
        JsonPath.read(
            mvc.perform(refreshRequest(refresh))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            "$.refreshToken");
    // Presenting the rotated token's predecessor again is reuse: it ends the sign-in and logs a
    // warning, which is the event worth checking here.
    mvc.perform(refreshRequest(refresh)).andExpect(status().isUnauthorized());

    mvc.perform(
            post("/login")
                .param("login", name.toUpperCase())
                .param("password", PASSWORD)
                .with(csrf()))
        .andExpect(redirectedUrl("/"));
    mvc.perform(
            post("/login")
                .param("login", email)
                .param("password", "wrong horse battery")
                .with(csrf()))
        .andExpect(redirectedUrl("/login?error"));

    assertThat(captured.list).anyMatch(event -> event.getLevel() == Level.WARN);
    assertThat(logText())
        .doesNotContain(PASSWORD, "wrong horse battery", email, verifyToken, access, refresh)
        .doesNotContain(rotated);
  }

  private static MockHttpServletRequestBuilder apiLogin(String login, String password) {
    return post("/api/v1/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, password));
  }

  private static MockHttpServletRequestBuilder refreshRequest(String refreshToken) {
    return post("/api/v1/auth/refresh")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"refreshToken\":\"%s\"}".formatted(refreshToken));
  }

  private String logText() {
    StringBuilder text = new StringBuilder();
    for (ILoggingEvent event : captured.list) {
      text.append(event.getFormattedMessage()).append('\n');
      if (event.getThrowableProxy() != null) {
        text.append(event.getThrowableProxy().getMessage()).append('\n');
      }
    }
    return text.toString();
  }

  private static String tokenIn(String mailText) {
    Matcher matcher = VERIFY_TOKEN.matcher(mailText);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private static Logger root() {
    return (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
  }
}
