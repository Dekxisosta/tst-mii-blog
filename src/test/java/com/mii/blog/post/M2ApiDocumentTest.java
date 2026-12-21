package com.mii.blog.post;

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

/**
 * The published OpenAPI document (springdoc, spec section 11 "Contract") must list every M2
 * endpoint of contracts.md, and must say which of them need a sign-in.
 */
@SpringBootTest
@AutoConfigureMockMvc
class M2ApiDocumentTest extends PostgresTest {

  /** One operation of the M2 endpoint table; {@code signedIn} is false for public ones. */
  private record Operation(String method, String path, boolean signedIn) {

    @Override
    public String toString() {
      return method.toUpperCase() + " " + path;
    }
  }

  private static final List<Operation> M2 =
      List.of(
          new Operation("get", "/api/v1/posts", false),
          new Operation("get", "/api/v1/posts/{slug}", false),
          new Operation("get", "/api/v1/me/posts", true),
          new Operation("get", "/api/v1/me/posts/{id}", true),
          new Operation("post", "/api/v1/posts", true),
          new Operation("put", "/api/v1/posts/{id}", true),
          new Operation("patch", "/api/v1/posts/{id}/status", true),
          new Operation("delete", "/api/v1/posts/{id}", true),
          new Operation("post", "/api/v1/posts/{id}/restore", true),
          new Operation("get", "/api/v1/posts/{id}/revisions", true),
          new Operation("get", "/api/v1/categories", false),
          new Operation("post", "/api/v1/categories", true),
          new Operation("put", "/api/v1/categories/{id}", true),
          new Operation("delete", "/api/v1/categories/{id}", true),
          new Operation("get", "/api/v1/tags", false));

  @Autowired private MockMvc mvc;

  @Test
  void listsEveryM2EndpointUnderItsPath() throws Exception {
    Map<String, Object> paths = section(document(), "paths");

    List<String> missing = new ArrayList<>();
    for (Operation operation : M2) {
      Map<String, Object> path = map(paths.get(operation.path()));
      if (path == null || !path.containsKey(operation.method())) {
        missing.add(operation.toString());
      }
    }

    assertThat(missing).isEmpty();
  }

  @Test
  void declaresASignInOnlyWhereTheAccessColumnNeedsOne() throws Exception {
    Map<String, Object> document = document();
    Map<String, Object> paths = section(document, "paths");
    Map<String, Object> schemes = section(map(document.get("components")), "securitySchemes");

    List<String> wrong = new ArrayList<>();
    for (Operation operation : M2) {
      Map<String, Object> path = map(paths.get(operation.path()));
      Map<String, Object> described = path == null ? null : map(path.get(operation.method()));
      if (described == null) {
        continue; // Reported by the test above.
      }
      List<Map<String, Object>> security = list(described.get("security"));
      boolean declared = security != null && !security.isEmpty();
      if (declared != operation.signedIn()) {
        wrong.add(operation + " security=" + security);
      } else if (declared
          && security.stream().noneMatch(r -> r.keySet().stream().anyMatch(schemes::containsKey))) {
        wrong.add(operation + " names no security scheme of the document");
      }
    }

    assertThat(wrong).isEmpty();
  }

  @Test
  void theDocumentIsServedToEveryoneOutsideProd() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
  }

  private Map<String, Object> document() throws Exception {
    String body =
        mvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$");
  }

  private static Map<String, Object> section(Map<String, Object> from, String key) {
    Map<String, Object> found = from == null ? null : map(from.get(key));
    return found == null ? Map.of() : found;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> map(Object value) {
    return value instanceof Map<?, ?> ? (Map<String, Object>) value : null;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Object value) {
    return value instanceof List<?> ? (List<Map<String, Object>>) value : null;
  }
}
