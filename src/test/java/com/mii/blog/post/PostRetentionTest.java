package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The 30 days after a delete: a second delete does not restart them, and expiry keeps the post. */
class PostRetentionTest extends PostLifecycleSupport {

  private String deletedAtOf(UUID id) {
    return jdbc.queryForObject(
        "select coalesce(deleted_at::text, '') from posts where id = ?", String.class, id);
  }

  @Test
  void deletingAgainDoesNotRestartTheThirtyDays() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNoContent());
    String deletedAt = deletedAtOf(id);

    clock.advance(Duration.ofDays(29));
    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNotFound());
    assertThat(deletedAtOf(id)).isEqualTo(deletedAt);

    clock.advance(Duration.ofDays(1).plusSeconds(1));
    send(post("/api/v1/posts/{id}/restore", id), author, "")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:restore-expired"));
  }

  @Test
  void anExpiredPostStaysDeletedWithItsStatusAndNothingIsAudited() throws Exception {
    Account author = account(Role.AUTHOR);
    Account editor = account(Role.EDITOR);
    UUID id = newDraft(author);
    change(author, id, "PUBLISHED", null).andExpect(status().isOk());
    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNoContent());
    String deletedAt = deletedAtOf(id);

    clock.advance(Duration.ofDays(30).plusSeconds(1));
    send(post("/api/v1/posts/{id}/restore", id), editor, "")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:restore-expired"));
    send(post("/api/v1/posts/{id}/restore", id), author, "").andExpect(status().isConflict());

    assertThat(deletedAtOf(id)).isEqualTo(deletedAt);
    assertThat(jdbc.queryForObject("select status from posts where id = ?", String.class, id))
        .isEqualTo("PUBLISHED");
    assertThat(version(id)).isEqualTo(2);
    assertThat(audit.actionsOn(id)).isEmpty();
  }
}
