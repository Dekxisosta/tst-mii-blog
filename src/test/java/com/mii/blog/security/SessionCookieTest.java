package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.mii.blog.support.PostgresTest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Needs a real server: the container writes the session cookie, which MockMvc does not do. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SessionCookieTest extends PostgresTest {

  @LocalServerPort private int port;

  @Test
  void marksTheSessionCookieSecureHttpOnlyAndSameSite() throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      // Refusing a protected page starts a session to remember where the visitor was going.
      HttpResponse<Void> response =
          client.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/profile")).build(),
              HttpResponse.BodyHandlers.discarding());

      assertThat(response.statusCode()).isEqualTo(302);
      assertThat(response.headers().firstValue("Set-Cookie").orElseThrow())
          .contains("JSESSIONID=", "Secure", "HttpOnly", "SameSite=Lax");
    }
  }
}
