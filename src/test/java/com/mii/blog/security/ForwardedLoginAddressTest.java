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

/**
 * Outside prod the server does not trust X-Forwarded-For, so a client that changes the header gets
 * no new limit. Needs a real server: the header is read by the server, not by MockMvc.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "mii.security.rate-limit.login.capacity=2")
class ForwardedLoginAddressTest extends PostgresTest {

  @LocalServerPort private int port;

  @Test
  void aChangedForwardedAddressDoesNotResetTheLoginLimit() throws Exception {
    assertThat(login("198.51.100.1")).isEqualTo(401);
    assertThat(login("198.51.100.2")).isEqualTo(401);

    assertThat(login("198.51.100.3")).isEqualTo(429);
  }

  private int login(String forwardedFor) throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpRequest request =
          HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
              .header("Content-Type", "application/json")
              .header("X-Forwarded-For", forwardedFor)
              .POST(
                  HttpRequest.BodyPublishers.ofString(
                      "{\"login\":\"nobody_fwd\",\"password\":\"wrong horse battery\"}"))
              .build();
      return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
  }
}
