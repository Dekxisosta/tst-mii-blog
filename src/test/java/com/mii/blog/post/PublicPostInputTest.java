package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Input the public endpoints must refuse with a client error, never a server error. */
class PublicPostInputTest extends PublicPostSupport {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "a%2Fb",
        "%2e%2e",
        "%2F",
        "%00",
        "%20",
        "%C3%A9",
        "%F0%9F%98%80",
        "A",
        "-a",
        "a--b"
      })
  void refusesOddSlugsWithAClientError(String path) throws Exception {
    mvc.perform(get(URI.create("/api/v1/posts/" + path))).andExpect(status().is4xxClientError());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "page=",
        "page=%20",
        "page=1&page=2",
        "page=%D9%A1",
        "page=%2B1",
        "size=",
        "size=%2B5",
        "size=1e2",
        "size=0",
        "size=101",
        "tag=",
        "tag=%2e%2e",
        "category=%00",
        "category=UPPER",
        "author=",
        "author=%ED%A0%80",
        "author=a%20b",
        "author=%E2%80%8Bxyz"
      })
  void refusesOddQueriesWithBadRequest(String query) throws Exception {
    mvc.perform(get(URI.create("/api/v1/posts?" + query))).andExpect(status().isBadRequest());
  }

  @Test
  void answersAnAcceptHeaderItCannotGiveWithNotAcceptable() throws Exception {
    mvc.perform(get("/api/v1/posts").header("Accept", "application/xml"))
        .andExpect(status().isNotAcceptable());
  }

  @Test
  void refusesWritesToThePublicPathsWithoutSignIn() throws Exception {
    String slug = "some-" + unique();
    mvc.perform(post("/api/v1/posts/{slug}", slug)).andExpect(status().is4xxClientError());
    mvc.perform(put("/api/v1/posts/{slug}", slug)).andExpect(status().is4xxClientError());
    mvc.perform(delete("/api/v1/posts/{slug}", slug)).andExpect(status().is4xxClientError());
    mvc.perform(post("/api/v1/tags")).andExpect(status().is4xxClientError());
  }

  @Test
  void refusesWritesToThePublicPathsForStaffToo() throws Exception {
    Account admin = account(Role.ADMIN);
    send(post("/api/v1/tags"), admin, "{}").andExpect(status().is4xxClientError());
  }
}
