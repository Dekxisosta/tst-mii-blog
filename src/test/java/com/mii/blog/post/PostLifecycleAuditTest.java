package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Who changed a post of another author is written down, and nothing else is. */
class PostLifecycleAuditTest extends PostLifecycleSupport {

  /** Each audit entry as the action and the actor who took it. */
  private List<String> entriesOn(UUID id) {
    return jdbc.queryForList(
        "select action || ' ' || actor_id::text from audit_log where target_id = ? order by"
            + " created_at, action",
        String.class,
        id);
  }

  @ParameterizedTest
  @EnumSource(
      value = Role.class,
      names = {"EDITOR", "ADMIN"})
  void anEditorsChangesToAnotherAuthorsPostAreAuditedWithTheEditor(Role role) throws Exception {
    Account author = account(Role.AUTHOR);
    Account editor = account(role);
    UUID id = newDraft(author);

    change(editor, id, "PUBLISHED", null).andExpect(status().isOk());
    send(delete("/api/v1/posts/{id}", id), editor, "").andExpect(status().isNoContent());
    send(post("/api/v1/posts/{id}/restore", id), editor, "").andExpect(status().isOk());

    assertThat(entriesOn(id))
        .containsExactlyInAnyOrder(
            "POST_STATUS_CHANGED " + editor.id(),
            "POST_DELETED " + editor.id(),
            "POST_RESTORED " + editor.id());
  }

  @Test
  void refusedAndUnchangedRequestsAreNotAudited() throws Exception {
    Account author = account(Role.AUTHOR);
    Account editor = account(Role.EDITOR);
    UUID id = newDraft(author);

    change(editor, id, "PUBLISHED", null).andExpect(status().isOk());
    // A version read before the publication is stale: refused.
    Map<String, Object> stale = new HashMap<>();
    stale.put("status", "ARCHIVED");
    stale.put("version", 0);
    send(patch("/api/v1/posts/{id}/status", id), editor, stale).andExpect(status().isConflict());
    // Same status again: nothing changes.
    change(editor, id, "PUBLISHED", null).andExpect(status().isOk());
    // Delete twice: the second is not found.
    send(delete("/api/v1/posts/{id}", id), editor, "").andExpect(status().isNoContent());
    send(delete("/api/v1/posts/{id}", id), editor, "").andExpect(status().isNotFound());

    assertThat(entriesOn(id))
        .containsExactly("POST_STATUS_CHANGED " + editor.id(), "POST_DELETED " + editor.id());
  }
}
