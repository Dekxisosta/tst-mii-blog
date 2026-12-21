package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Who may change a post's status, delete it or restore it: not a stranger, not a demoted author,
 * and not anyone who is not signed in.
 */
class PostLifecycleAccessTest extends PostLifecycleSupport {

  private static MockHttpServletRequestBuilder request(String operation, UUID id) {
    return switch (operation) {
      case "status" -> patch("/api/v1/posts/{id}/status", id);
      case "delete" -> delete("/api/v1/posts/{id}", id);
      case "restore" -> post("/api/v1/posts/{id}/restore", id);
      default -> throw new IllegalArgumentException(operation);
    };
  }

  private Object body(String operation, UUID id) {
    if (!operation.equals("status")) {
      return "";
    }
    Map<String, Object> body = new HashMap<>();
    body.put("status", "ARCHIVED");
    body.put("version", version(id));
    return body;
  }

  private ResultActions act(String operation, Account caller, UUID id) throws Exception {
    return send(request(operation, id), caller, body(operation, id));
  }

  /** The status, deletion and version of a post, to show that a refused request changed nothing. */
  private String stateOf(UUID id) {
    return jdbc.queryForObject(
        "select status || ' ' || (deleted_at is not null) || ' ' || version from posts where id = ?",
        String.class,
        id);
  }

  private void setState(UUID id, String status, boolean deleted) {
    jdbc.update(
        "update posts set status = ?, deleted_at = case when ? then now() end where id = ?",
        status,
        deleted,
        id);
  }

  @ParameterizedTest
  @ValueSource(strings = {"status", "delete", "restore"})
  void aCallerNotSignedInIsRefusedAndNothingChanges(String operation) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "PUBLISHED", null).andExpect(status().isOk());
    String before = stateOf(id);

    mvc.perform(
            request(operation, id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body(operation, id))))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));

    assertThat(stateOf(id)).isEqualTo(before);
  }

  /** A demoted author loses every write to their posts, live or deleted. */
  @ParameterizedTest
  @ValueSource(strings = {"status", "delete", "restore"})
  void aDemotedAuthorIsForbiddenOnLiveAndDeletedPosts(String operation) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID live = newDraft(author);
    UUID deleted = newDraft(author);
    change(author, live, "PUBLISHED", null).andExpect(status().isOk());
    change(author, deleted, "PUBLISHED", null).andExpect(status().isOk());
    send(delete("/api/v1/posts/{id}", deleted), author, "").andExpect(status().isNoContent());
    jdbc.update("update users set role = 'USER' where id = ?", author.id());

    for (UUID id : new UUID[] {live, deleted}) {
      String before = stateOf(id);
      act(operation, author, id).andExpect(status().isForbidden());
      assertThat(stateOf(id)).isEqualTo(before);
    }
  }

  /**
   * Another author learns nothing: a public post says 403, anything else 404. A restore of a post
   * that is not deleted is refused the same way.
   */
  @ParameterizedTest
  @CsvSource({
    "DRAFT,false,404",
    "SCHEDULED,false,404",
    "ARCHIVED,false,404",
    "PUBLISHED,true,404",
    "PUBLISHED,false,403"
  })
  void anotherAuthorIsRefusedOnEveryOperation(String state, boolean deleted, int expected)
      throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    setState(id, state, deleted);
    Account stranger = account(Role.AUTHOR);

    for (String operation : new String[] {"status", "delete", "restore"}) {
      String before = stateOf(id);
      act(operation, stranger, id).andExpect(status().is(expected));
      assertThat(stateOf(id)).as(operation).isEqualTo(before);
    }
  }
}
