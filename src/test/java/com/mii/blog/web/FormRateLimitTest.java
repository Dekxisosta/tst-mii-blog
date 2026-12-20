package com.mii.blog.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Each test uses its own address, so they do not use up each other's limits. */
@SpringBootTest(
    properties = {
      "mii.security.rate-limit.register.capacity=1",
      "mii.security.rate-limit.reset-password.capacity=1",
      "mii.security.rate-limit.forgot-password.capacity=1",
      "mii.security.rate-limit.forgot-password-email.capacity=1"
    })
@AutoConfigureMockMvc
@Transactional
class FormRateLimitTest extends PostgresTest {

  @Autowired private MockMvc mvc;

  @Test
  void limitsValidRegistrationsOnly() throws Exception {
    for (int i = 0; i < 3; i++) {
      send(post("/register").param("username", "!"), "10.2.0.1").andExpect(status().isOk());
    }
    MockHttpServletRequestBuilder valid =
        post("/register")
            .param("username", "limit_page")
            .param("email", "limit.page@example.com")
            .param("password", "correct horse battery");

    send(valid, "10.2.0.1").andExpect(status().is3xxRedirection());

    expectLimited(send(valid, "10.2.0.1"));
  }

  @Test
  void limitsValidResetRequestsOnly() throws Exception {
    for (int i = 0; i < 3; i++) {
      send(post("/forgot-password").param("email", "not-one"), "10.2.0.2")
          .andExpect(status().isOk());
    }

    send(post("/forgot-password").param("email", "limit.one@example.com"), "10.2.0.2")
        .andExpect(status().is3xxRedirection());

    expectLimited(
        send(post("/forgot-password").param("email", "limit.two@example.com"), "10.2.0.2"));
  }

  @Test
  void limitsResetMailsPerEmailFromAnyAddress() throws Exception {
    MockHttpServletRequestBuilder attempt =
        post("/forgot-password").param("email", "flooded.page@example.com");

    send(attempt, "10.2.0.3").andExpect(status().is3xxRedirection());

    expectLimited(send(attempt, "10.2.0.4"));
  }

  @Test
  void limitsValidPasswordResetsOnly() throws Exception {
    for (int i = 0; i < 3; i++) {
      send(post("/reset-password").param("token", "none").param("password", "short"), "10.2.0.5")
          .andExpect(status().isOk());
    }
    MockHttpServletRequestBuilder valid =
        post("/reset-password").param("token", "none").param("password", "correct horse battery");

    send(valid, "10.2.0.5").andExpect(status().isOk());

    expectLimited(send(valid, "10.2.0.5"));
  }

  private ResultActions send(MockHttpServletRequestBuilder request, String address)
      throws Exception {
    return mvc.perform(
        request
            .with(csrf())
            .with(servletRequest -> {
              servletRequest.setRemoteAddr(address);
              return servletRequest;
            }));
  }

  private static void expectLimited(ResultActions result) throws Exception {
    result
        .andExpect(status().isTooManyRequests())
        .andExpect(header().exists("Retry-After"))
        .andExpect(content().string(containsString("Too many attempts.")));
  }
}
