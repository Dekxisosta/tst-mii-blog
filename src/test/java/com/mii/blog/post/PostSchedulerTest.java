package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

class PostSchedulerTest extends PostLifecycleSupport {

  @Autowired private PostScheduler scheduler;
  @Autowired private ScheduledTaskHolder tasks;

  private String statusOf(UUID id) {
    return jdbc.queryForObject("select status from posts where id = ?", String.class, id);
  }

  @Test
  void publishesWhatIsDueAndNothingElse() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID due = newDraft(author);
    UUID later = newDraft(author);
    UUID deleted = newDraft(author);
    var soon = clock.instant().plus(Duration.ofHours(1));
    change(author, due, "SCHEDULED", soon).andExpect(status().isOk());
    change(author, later, "SCHEDULED", soon.plusSeconds(1)).andExpect(status().isOk());
    change(author, deleted, "SCHEDULED", soon).andExpect(status().isOk());
    jdbc.update("update posts set deleted_at = now() where id = ?", deleted);

    clock.advance(Duration.ofHours(1));
    scheduler.publishDue();
    scheduler.publishDue();

    send(get("/api/v1/me/posts/{id}", due), author, "")
        .andExpect(jsonPath("$.status").value("PUBLISHED"))
        .andExpect(jsonPath("$.publishedAt").value(soon.toString()))
        .andExpect(jsonPath("$.updatedAt").value(soon.toString()))
        .andExpect(jsonPath("$.publishAt").isEmpty())
        .andExpect(jsonPath("$.version").value(2));
    assertThat(statusOf(later)).isEqualTo("SCHEDULED");
    assertThat(statusOf(deleted)).isEqualTo("SCHEDULED");
    assertThat(audit.actionsOn(due)).isEmpty();
  }

  @Test
  void anEditStartedBeforeThePublicationIsRefused() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "SCHEDULED", clock.instant().plusSeconds(60)).andExpect(status().isOk());
    Map<String, Object> edit = draft();
    edit.put("version", version(id));

    clock.advance(Duration.ofSeconds(60));
    scheduler.publishDue();

    send(put("/api/v1/posts/{id}", id), author, edit)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));
  }

  @Test
  void runsEveryThirtySeconds() {
    assertThat(tasks.getScheduledTasks())
        .filteredOn(task -> task.toString().contains("PostScheduler"))
        .singleElement()
        .satisfies(task ->
            assertThat(((FixedDelayTask) task.getTask()).getIntervalDuration())
                .isEqualTo(Duration.ofSeconds(30)));
  }
}
