package com.mii.blog.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.support.PostgresTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * The security headers must be on every answer of both chains, errors included. A header that is
 * missing from a 400 or a redirect is still a missing header.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityHeadersOnAnswersTest extends PostgresTest {

  private static final String CSP =
      "default-src 'self'; img-src 'self' data:; object-src 'none';"
          + " base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

  @Autowired private MockMvc mvc;

  @Test
  void apiAnswersCarryTheHeadersIncludingErrors() throws Exception {
    assertHeaders(json("/api/v1/auth/login", "{\"login\":"), 400); // malformed body
    assertHeaders(json("/api/v1/auth/login", "{\"login\":\"\",\"password\":\"x\"}"), 400);
    assertHeaders(
        json(
            "/api/v1/auth/login",
            "{\"login\":\"nobody_here\",\"password\":\"wrong horse battery\"}"),
        401);
    assertHeaders(get("/api/v1/users/me"), 401);
    assertHeaders(
        json("/api/v1/auth/logout", "{\"refreshToken\":\"x\"}")
            .header("Authorization", "Bearer not.a.token"),
        401);
  }

  @Test
  void webAnswersCarryTheHeadersIncludingErrors() throws Exception {
    assertHeaders(get("/profile"), 302);
    assertHeaders(get("/no-such-page"), 404);
    assertHeaders(post("/login").param("login", "a").param("password", "b"), 403);
  }

  private MockHttpServletRequestBuilder json(String path, String body) {
    return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
  }

  private void assertHeaders(MockHttpServletRequestBuilder request, int code) throws Exception {
    mvc.perform(request.secure(true))
        .andExpect(status().is(code))
        .andExpect(header().string("Content-Security-Policy", CSP))
        .andExpect(
            header().string("Strict-Transport-Security", "max-age=31536000 ; includeSubDomains"))
        .andExpect(header().string("X-Content-Type-Options", "nosniff"))
        .andExpect(header().string("X-Frame-Options", "DENY"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"));
  }
}
