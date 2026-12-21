package com.mii.blog.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.support.PostgresTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ApiDocsTest extends PostgresTest {

  @Autowired private MockMvc mvc;

  @Test
  void servesTheApiDocumentationOutsideProd() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
  }

  @Test
  void asksForTheBearerTokenOnExactlyTheSignedInOperations() throws Exception {
    Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(document(), "$.paths");

    List<String> signedIn = new ArrayList<>();
    paths.forEach((path, operations) ->
        operations.forEach((method, operation) -> {
          if (operation.containsKey("security")) {
            assertThat(operation.get("security")).isEqualTo(List.of(Map.of("bearer", List.of())));
            signedIn.add(method + " " + path);
          }
        }));

    assertThat(signedIn)
        .containsExactlyInAnyOrder(
            "post /api/v1/auth/logout",
            "get /api/v1/users/me",
            "put /api/v1/users/me",
            "get /api/v1/admin/users",
            "patch /api/v1/admin/users/{id}",
            "post /api/v1/categories",
            "put /api/v1/categories/{id}",
            "delete /api/v1/categories/{id}",
            "get /api/v1/me/posts",
            "get /api/v1/me/posts/{id}",
            "post /api/v1/posts",
            "put /api/v1/posts/{id}",
            "patch /api/v1/posts/{id}/status",
            "delete /api/v1/posts/{id}",
            "post /api/v1/posts/{id}/restore",
            "get /api/v1/posts/{id}/revisions");
  }

  private String document() throws Exception {
    return mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
  }
}
