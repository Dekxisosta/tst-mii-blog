package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * The whole account story over HTTP against a real server: register, read the verification mail,
 * verify, sign in by e-mail and by username, refresh, sign out. Not transactional, because the
 * verification mail is sent after commit.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthFlowTest extends PostgresTest {

  private static final String PASSWORD = "correct horse battery";
  private static final String NEW_PASSWORD = "another horse battery";
  private static final Pattern RESET_TOKEN =
      Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)");
  private static final Pattern VERIFY_TOKEN =
      Pattern.compile("verify-email\\?token=([A-Za-z0-9_-]+)");

  @LocalServerPort private int port;
  @MockitoBean private JavaMailSender mail;

  @Test
  void registerVerifySignInRefreshAndSignOutOverHttp() throws Exception {
    String name = "flow_" + UUID.randomUUID().toString().substring(0, 8);
    String email = name + "@example.com";

    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpResponse<String> registered =
          post(
              client,
              "/api/v1/auth/register",
              "{\"username\":\"%s\",\"email\":\"%s\",\"password\":\"%s\"}"
                  .formatted(name, email, PASSWORD),
              null);
      assertThat(registered.statusCode()).isEqualTo(201);
      assertThat(JsonPath.<Boolean>read(registered.body(), "$.emailVerified")).isFalse();

      ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
      // The mail goes out on a background thread, so wait for it.
      verify(mail, timeout(5000)).send(sent.capture());
      assertThat(sent.getValue().getTo()).containsExactly(email);
      String verifyToken = tokenIn(sent.getValue().getText());

      // Before the link is used, a correct password is answered with "not verified".
      assertThat(post(client, "/api/v1/auth/login", login(email, PASSWORD), null).statusCode())
          .isEqualTo(403);

      assertThat(
              post(
                      client,
                      "/api/v1/auth/verify-email",
                      "{\"token\":\"%s\"}".formatted(verifyToken),
                      null)
                  .statusCode())
          .isEqualTo(204);
      // The link works once.
      assertThat(
              post(
                      client,
                      "/api/v1/auth/verify-email",
                      "{\"token\":\"%s\"}".formatted(verifyToken),
                      null)
                  .statusCode())
          .isEqualTo(400);

      HttpResponse<String> byEmail =
          post(client, "/api/v1/auth/login", login(email, PASSWORD), null);
      assertThat(byEmail.statusCode()).isEqualTo(200);
      assertThat(JsonPath.<String>read(byEmail.body(), "$.tokenType")).isEqualTo("Bearer");
      assertThat(JsonPath.<Integer>read(byEmail.body(), "$.expiresIn")).isEqualTo(900);
      assertThat(byEmail.headers().firstValue("Set-Cookie")).isEmpty();

      HttpResponse<String> byName =
          post(client, "/api/v1/auth/login", login(name.toUpperCase(Locale.ROOT), PASSWORD), null);
      assertThat(byName.statusCode()).isEqualTo(200);
      String access = JsonPath.read(byName.body(), "$.accessToken");
      String refresh = JsonPath.read(byName.body(), "$.refreshToken");

      HttpResponse<String> refreshed =
          post(
              client, "/api/v1/auth/refresh", "{\"refreshToken\":\"%s\"}".formatted(refresh), null);
      assertThat(refreshed.statusCode()).isEqualTo(200);
      String rotated = JsonPath.read(refreshed.body(), "$.refreshToken");
      assertThat(rotated).isNotEqualTo(refresh);

      String logout = "{\"refreshToken\":\"%s\"}".formatted(rotated);
      assertThat(post(client, "/api/v1/auth/logout", logout, null).statusCode()).isEqualTo(401);
      assertThat(post(client, "/api/v1/auth/logout", logout, access).statusCode()).isEqualTo(204);

      HttpResponse<String> afterSignOut = post(client, "/api/v1/auth/refresh", logout, null);
      assertThat(afterSignOut.statusCode()).isEqualTo(401);
      assertThat(JsonPath.<String>read(afterSignOut.body(), "$.type"))
          .isEqualTo("urn:mii:problem:invalid-refresh-token");

      // Forgotten password. The sign-in by e-mail is still open, and so is the signed-out
      // sign-in's access token, which only the reset can end before it expires.
      String emailRefresh = JsonPath.read(byEmail.body(), "$.refreshToken");
      assertThat(
              post(
                      client,
                      "/api/v1/auth/forgot-password",
                      "{\"email\":\"%s\"}".formatted(email),
                      null)
                  .statusCode())
          .isEqualTo(202);
      assertThat(
              post(
                      client,
                      "/api/v1/auth/forgot-password",
                      "{\"email\":\"nobody_%s@example.com\"}".formatted(name),
                      null)
                  .statusCode())
          .isEqualTo(202);
      // A fresh captor: the one above already holds the verification mail. Only one reset mail
      // goes out, because the unknown address is never mailed.
      ArgumentCaptor<SimpleMailMessage> mails = ArgumentCaptor.forClass(SimpleMailMessage.class);
      verify(mail, timeout(5000).times(2)).send(mails.capture());
      String resetToken = resetTokenIn(mails.getAllValues().getLast().getText());
      String resetBody =
          "{\"token\":\"%s\",\"password\":\"%s\"}".formatted(resetToken, NEW_PASSWORD);

      assertThat(post(client, "/api/v1/auth/reset-password", resetBody, null).statusCode())
          .isEqualTo(204);
      assertThat(post(client, "/api/v1/auth/reset-password", resetBody, null).statusCode())
          .isEqualTo(400);

      assertThat(post(client, "/api/v1/auth/login", login(email, PASSWORD), null).statusCode())
          .isEqualTo(401);
      HttpResponse<String> afterReset =
          post(client, "/api/v1/auth/login", login(email, NEW_PASSWORD), null);
      assertThat(afterReset.statusCode()).isEqualTo(200);
      String newAccess = JsonPath.read(afterReset.body(), "$.accessToken");
      String newRefresh = JsonPath.read(afterReset.body(), "$.refreshToken");

      assertThat(
              post(
                      client,
                      "/api/v1/auth/refresh",
                      "{\"refreshToken\":\"%s\"}".formatted(emailRefresh),
                      null)
                  .statusCode())
          .isEqualTo(401);
      assertThat(post(client, "/api/v1/auth/logout", logout, access).statusCode()).isEqualTo(401);

      String newLogout = "{\"refreshToken\":\"%s\"}".formatted(newRefresh);
      assertThat(post(client, "/api/v1/auth/logout", newLogout, newAccess).statusCode())
          .isEqualTo(204);
    }
  }

  private static String resetTokenIn(String mailText) {
    Matcher matcher = RESET_TOKEN.matcher(mailText);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  private HttpResponse<String> post(HttpClient client, String path, String json, String bearer)
      throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json));
    if (bearer != null) {
      request.header("Authorization", "Bearer " + bearer);
    }
    return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String login(String login, String password) {
    return "{\"login\":\"%s\",\"password\":\"%s\"}".formatted(login, password);
  }

  private static String tokenIn(String mailText) {
    Matcher matcher = VERIFY_TOKEN.matcher(mailText);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }
}
