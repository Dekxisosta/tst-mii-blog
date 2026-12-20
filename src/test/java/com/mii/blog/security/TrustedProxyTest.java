package com.mii.blog.security;

import static com.mii.blog.security.ForwardedAddressTest.reset;
import static org.assertj.core.api.Assertions.assertThat;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * The setting of prod. The test connects from localhost, which Tomcat trusts as a proxy, so the
 * last address in the header plays the one that the proxy appended.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "server.forward-headers-strategy=native",
      "mii.security.rate-limit.reset-password.capacity=2"
    })
class TrustedProxyTest extends PostgresTest {

  @LocalServerPort private int port;

  @Test
  void countsTheAddressTheProxySawNotWhatTheClientClaimed() throws Exception {
    assertThat(reset(port, "198.51.100.1, 203.0.113.9")).isEqualTo(400);
    assertThat(reset(port, "198.51.100.2, 203.0.113.9")).isEqualTo(400);

    assertThat(reset(port, "198.51.100.3, 203.0.113.9")).isEqualTo(429);
    assertThat(reset(port, "203.0.113.10")).isEqualTo(400);
  }
}
