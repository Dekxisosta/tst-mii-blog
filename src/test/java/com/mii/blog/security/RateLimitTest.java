package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Each test uses its own address, so they do not use up each other's limits. */
@SpringBootTest(
    properties = {
      "mii.security.rate-limit.login.capacity=2",
      "mii.security.rate-limit.register.capacity=2",
      "mii.security.rate-limit.forgot-password.capacity=2",
      "mii.security.rate-limit.reset-password.capacity=2",
      "mii.security.rate-limit.forgot-password-email.capacity=2"
    })
@AutoConfigureMockMvc
class RateLimitTest extends PostgresTest {

  @Autowired private MockMvc mvc;

  @ParameterizedTest
  @CsvSource({
    "login, 10.1.0.1",
    "register, 10.1.0.2",
    "forgot-password, 10.1.0.3",
    "reset-password, 10.1.0.4"
  })
  void limitsEachApiEndpointPerAddress(String endpoint, String address) throws Exception {
    // Passes validation everywhere; what each endpoint then answers does not matter here.
    String body =
        """
        {"login":"nobody_rl","password":"correct horse battery","token":"none",
         "email":"nobody.rl@example.com","username":"!"}
        """;
    if (endpoint.equals("register")) {
      body = body.replace("\"!\"", "\"limit_me\"");
    }

    for (int i = 0; i < 2; i++) {
      api(endpoint, body, address)
          .andExpect(r -> assertThat(r.getResponse().getStatus()).isNotEqualTo(429));
    }

    api(endpoint, body, address)
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:rate-limited"));
    // Another email too: resets are also limited per email.
    api(endpoint, body.replace("nobody.rl@", "other.rl@"), address + "0")
        .andExpect(r -> assertThat(r.getResponse().getStatus()).isNotEqualTo(429));
  }

  @Test
  void limitsTheWebLoginTogetherWithTheApi() throws Exception {
    String body = "{\"login\":\"nobody_web\",\"password\":\"correct horse battery\"}";
    api("login", body, "10.1.0.5");
    webLogin("10.1.0.5").andExpect(redirectedUrl("/login?error"));

    webLogin("10.1.0.5")
        .andExpect(redirectedUrl("/login?error=limited"))
        .andExpect(header().exists("Retry-After"));
  }

  @Test
  void limitsResetMailsPerEmailFromAnyAddress() throws Exception {
    String body = "{\"email\":\"Flooded@example.com\"}";
    api("forgot-password", body, "10.1.1.1").andExpect(status().isAccepted());
    api("forgot-password", body.toLowerCase(), "10.1.1.2").andExpect(status().isAccepted());

    api("forgot-password", body, "10.1.1.3")
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(jsonPath("$.type").value("urn:mii:problem:rate-limited"));
  }

  @Test
  void countsAnIpv6NetworkAsOneClient() {
    assertThat(RateLimiter.clientKey("2001:db8:1:2:aaaa::1"))
        .isEqualTo(RateLimiter.clientKey("2001:db8:1:2:bbbb::2"))
        .isNotEqualTo(RateLimiter.clientKey("2001:db8:1:3::1"));
    assertThat(RateLimiter.clientKey("192.0.2.7")).isEqualTo("192.0.2.7");
  }

  private ResultActions api(String endpoint, String body, String address) throws Exception {
    return mvc.perform(
        post("/api/v1/auth/" + endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .with(request -> {
              request.setRemoteAddr(address);
              return request;
            }));
  }

  private ResultActions webLogin(String address) throws Exception {
    return mvc.perform(
        post("/login")
            .param("login", "nobody_web")
            .param("password", "correct horse battery")
            .with(csrf())
            .with(request -> {
              request.setRemoteAddr(address);
              return request;
            }));
  }
}
