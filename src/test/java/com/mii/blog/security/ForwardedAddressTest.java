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

/** Without a proxy setting, what a client writes into X-Forwarded-For changes nothing. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "mii.security.rate-limit.reset-password.capacity=2")
class ForwardedAddressTest extends PostgresTest {

  @LocalServerPort private int port;

  @Test
  void ignoresAForwardedAddress() throws Exception {
    assertThat(reset(port, "198.51.100.1")).isEqualTo(400);
    assertThat(reset(port, "198.51.100.2")).isEqualTo(400);

    assertThat(reset(port, "198.51.100.3")).isEqualTo(429);
  }

  /** A real request, because the server is what reads the header. */
  static int reset(int port, String forwardedFor) throws Exception {
    try (HttpClient client = HttpClient.newHttpClient()) {
      HttpRequest request =
          HttpRequest.newBuilder(
                  URI.create("http://localhost:" + port + "/api/v1/auth/reset-password"))
              .header("Content-Type", "application/json")
              .header("X-Forwarded-For", forwardedFor)
              .POST(
                  HttpRequest.BodyPublishers.ofString(
                      "{\"token\":\"none\",\"password\":\"correct horse battery\"}"))
              .build();
      return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
  }
}
