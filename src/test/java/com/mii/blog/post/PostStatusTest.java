package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class PostStatusTest extends PostLifecycleSupport {

  @Test
  void keepsTheFirstPublicationDate() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    String first = clock.instant().toString();

    change(author, id, "PUBLISHED", null)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.publishedAt").value(first))
        .andExpect(jsonPath("$.version").value(1));
    for (String status : List.of("ARCHIVED", "DRAFT", "PUBLISHED")) {
      clock.advance(Duration.ofDays(1));
      change(author, id, status, null)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.status").value(status))
          .andExpect(jsonPath("$.publishedAt").value(first));
    }
    change(author, id, "PUBLISHED", null).andExpect(jsonPath("$.version").value(4));
    assertThat(audit.actionsOn(id)).isEmpty();
  }

  @Test
  void schedulesOnlyAnUnpublishedPostForATimeToCome() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);

    for (var publishAt : new Duration[] {Duration.ZERO, Duration.ofHours(-1)}) {
      change(author, id, "SCHEDULED", clock.instant().plus(publishAt))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.type").value("urn:mii:problem:invalid-status-change"));
    }
    change(author, id, "SCHEDULED", null).andExpect(status().isConflict());

    var later = clock.instant().plus(Duration.ofHours(1));
    change(author, id, "SCHEDULED", later)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.publishAt").value(later.toString()))
        .andExpect(jsonPath("$.publishedAt").isEmpty());
    change(author, id, "DRAFT", later).andExpect(jsonPath("$.publishAt").isEmpty());

    change(author, id, "PUBLISHED", null).andExpect(status().isOk());
    change(author, id, "DRAFT", null).andExpect(status().isOk());
    change(author, id, "SCHEDULED", later).andExpect(status().isConflict());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"version\":0}",
        "{\"status\":\"published\",\"version\":0}",
        "{\"status\":\"PUBLISHED\"}",
        "{\"status\":\"PUBLISHED\",\"version\":-1}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"tomorrow\",\"version\":0}",
        "{\"status\":\"SCHEDULED\",\"publishAt\":\"+999999-01-01T00:00:00Z\",\"version\":0}"
      })
  void refusesBadInput(String body) throws Exception {
    Account author = account(Role.AUTHOR);

    send(patch("/api/v1/posts/{id}/status", newDraft(author)), author, body)
        .andExpect(status().isBadRequest());
  }

  @Test
  void refusesAStaleVersionAndIgnoresOtherFields() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    Map<String, Object> body = draft();
    body.put("status", "PUBLISHED");
    body.put("version", 3);
    body.put("publishedAt", "2000-01-01T00:00:00Z");

    send(patch("/api/v1/posts/{id}/status", id), author, body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));

    body.put("version", 0);
    send(patch("/api/v1/posts/{id}/status", id), author, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.publishedAt").value(clock.instant().toString()))
        .andExpect(jsonPath("$.title").value(org.hamcrest.Matchers.not(body.get("title"))));
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheAuthorAndEditorsChangeTheStatus(Role role) throws Exception {
    UUID id = newDraft(account(Role.AUTHOR));
    Account other = account(role);
    boolean editor = role == Role.EDITOR || role == Role.ADMIN;

    change(other, id, "PUBLISHED", null)
        .andExpect(
            editor
                ? status().isOk()
                : role == Role.AUTHOR ? status().isNotFound() : status().isForbidden());

    assertThat(audit.actionsOn(id))
        .isEqualTo(editor ? List.of(AuditAction.POST_STATUS_CHANGED) : List.of());
  }
}
