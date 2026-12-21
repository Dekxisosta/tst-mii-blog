package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

/** Bad JSON, dates, numbers and ids are refused with a 4xx and change nothing, never a 500. */
class PostLifecycleBadInputTest extends PostLifecycleSupport {

  private String stateOf(UUID id) {
    return jdbc.queryForObject(
        "select status || ' ' || version from posts where id = ?", String.class, id);
  }

  /** Refused with 400 and nothing else. */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"status\":\"PUBLISHED\",\"version\":0",
        "[]",
        "\"PUBLISHED\"",
        "null",
        "{\"status\":\"PUBLISHED\",\"version\":99999999999999999999}",
        "{\"status\":\"PUBLISHED\",\"version\":1e400}",
        "{\"status\":null,\"version\":0}",
        "{\"status\":\"published\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"2026-13-40T00:00:00Z\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"9999-12-31T00:00:00.000001Z\",\"version\":0}"
      })
  void refusesMalformedInputWith400(String body) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    String before = stateOf(id);

    send(patch("/api/v1/posts/{id}/status", id), author, body).andExpect(status().isBadRequest());
    assertThat(stateOf(id)).isEqualTo(before);
  }

  /**
   * Values at the edges of what the parser and the database take. The spec does not name the exact
   * answer, so these only require a client error, and that nothing changed.
   */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":1e30,\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":12345678901234567890,\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":-99999999999999,\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":253402300800,\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"0001-01-01T00:00:00Z\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"-1000000000-01-01T00:00:00Z\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"9999-12-31T23:59:59.999999999Z\",\"version\":0}",
        "{\"status\":\"PUBLISHED\",\"version\":-9223372036854775809}"
      })
  void edgeValuesAreClientErrorsAndChangeNothing(String body) throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    String before = stateOf(id);

    send(patch("/api/v1/posts/{id}/status", id), author, body)
        .andExpect(result -> assertThat(result.getResponse().getStatus()).isBetween(400, 499));
    assertThat(stateOf(id)).isEqualTo(before);
  }

  @Test
  void aNonUuidIdIsA400ForEveryOperation() throws Exception {
    Account editor = account(Role.EDITOR);

    send(patch("/api/v1/posts/{id}/status", "not-a-uuid"), editor, "{\"status\":\"DRAFT\"}")
        .andExpect(status().isBadRequest());
    send(delete("/api/v1/posts/{id}", "not-a-uuid"), editor, "").andExpect(status().isBadRequest());
    send(post("/api/v1/posts/{id}/restore", "not-a-uuid"), editor, "")
        .andExpect(status().isBadRequest());
  }

  @Test
  void anUnknownPostIsNotFoundForStatusChanges() throws Exception {
    Account editor = account(Role.EDITOR);

    send(
            patch("/api/v1/posts/{id}/status", UUID.randomUUID()),
            editor,
            "{\"status\":\"PUBLISHED\",\"version\":0}")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
  }

  @Test
  void aBodyThatIsNotJsonIsAnUnsupportedMediaType() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);

    mvc.perform(
            patch("/api/v1/posts/{id}/status", id)
                .header("Authorization", "Bearer " + author.token())
                .contentType(MediaType.TEXT_PLAIN)
                .content("status=PUBLISHED"))
        .andExpect(status().isUnsupportedMediaType());
    assertThat(stateOf(id)).isEqualTo("DRAFT 0");
  }
}
