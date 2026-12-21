package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/** A version read before the scheduler, a delete, a restore or an edit no longer counts. */
class PostStaleVersionTest extends PostLifecycleSupport {

  @Autowired private PostScheduler scheduler;

  private ResultActions setStatus(Account author, UUID id, String status, long version)
      throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("status", status);
    body.put("version", version);
    return send(patch("/api/v1/posts/{id}/status", id), author, body);
  }

  private String statusOf(UUID id) {
    return jdbc.queryForObject("select status from posts where id = ?", String.class, id);
  }

  @Test
  void aVersionReadBeforeTheScheduledPublicationIsStale() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "SCHEDULED", clock.instant().plusSeconds(60)).andExpect(status().isOk());
    long seen = version(id);

    clock.advance(Duration.ofSeconds(60));
    scheduler.publishDue();
    assertThat(version(id)).isEqualTo(seen + 1);

    setStatus(author, id, "ARCHIVED", seen)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));
    assertThat(statusOf(id)).isEqualTo("PUBLISHED");

    setStatus(author, id, "ARCHIVED", seen + 1)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ARCHIVED"));
  }

  @Test
  void aVersionReadBeforeADeleteAndRestoreIsStale() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "PUBLISHED", null).andExpect(status().isOk());
    long seen = version(id);

    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNoContent());
    send(post("/api/v1/posts/{id}/restore", id), author, "").andExpect(status().isOk());
    assertThat(version(id)).isEqualTo(seen + 2);

    setStatus(author, id, "ARCHIVED", seen)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));
    setStatus(author, id, "ARCHIVED", seen + 1)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));
    assertThat(statusOf(id)).isEqualTo("PUBLISHED");

    setStatus(author, id, "ARCHIVED", seen + 2).andExpect(status().isOk());
  }

  @Test
  void aDeletedPostAnswersNotFoundWhateverVersionIsSent() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNoContent());
    long current = version(id);

    for (long version : new long[] {0, current}) {
      setStatus(author, id, "PUBLISHED", version)
          .andExpect(status().isNotFound())
          .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
    }
    assertThat(version(id)).isEqualTo(current);
    assertThat(statusOf(id)).isEqualTo("DRAFT");
  }

  @Test
  void anEditMadeAfterTheVersionWasReadIsStaleForAStatusChange() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    Map<String, Object> edit = draft();
    edit.put("version", version(id));
    send(put("/api/v1/posts/{id}", id), author, edit).andExpect(status().isOk());

    setStatus(author, id, "PUBLISHED", 0)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));
    assertThat(statusOf(id)).isEqualTo("DRAFT");
  }
}
