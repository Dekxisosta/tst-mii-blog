package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.admin.AuditAction;
import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.ResultActions;

class PostDeletionTest extends PostLifecycleSupport {

  private ResultActions remove(Account account, UUID id) throws Exception {
    return send(delete("/api/v1/posts/{id}", id), account, "");
  }

  private ResultActions restore(Account account, UUID id) throws Exception {
    return send(post("/api/v1/posts/{id}/restore", id), account, "");
  }

  @Test
  void deletesSoftlyAndRestoresWithTheSameStatus() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = newDraft(author);
    change(author, id, "PUBLISHED", null).andExpect(status().isOk());

    remove(author, id).andExpect(status().isNoContent());
    remove(author, id)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
    change(author, id, "DRAFT", null).andExpect(status().isNotFound());

    restore(author, id)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("PUBLISHED"))
        .andExpect(jsonPath("$.deletedAt").isEmpty())
        .andExpect(jsonPath("$.version").value(3));
    // Again changes nothing.
    restore(author, id).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3));
    assertThat(audit.actionsOn(id)).isEmpty();
  }

  @Test
  void restoresForThirtyDaysAndNoLonger() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID kept = newDraft(author);
    UUID expired = newDraft(author);
    remove(author, kept).andExpect(status().isNoContent());
    remove(author, expired).andExpect(status().isNoContent());

    clock.advance(Duration.ofDays(30));
    restore(author, kept).andExpect(status().isOk());
    clock.advance(Duration.ofSeconds(1));
    restore(author, expired)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:restore-expired"));
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheAuthorAndEditorsDeleteAndRestore(Role role) throws Exception {
    UUID id = newDraft(account(Role.AUTHOR));
    Account other = account(role);
    boolean editor = role == Role.EDITOR || role == Role.ADMIN;
    var refused = role == Role.AUTHOR ? status().isNotFound() : status().isForbidden();

    remove(other, id).andExpect(editor ? status().isNoContent() : refused);
    restore(other, id).andExpect(editor ? status().isOk() : refused);

    if (editor) {
      assertThat(audit.actionsOn(id))
          .containsExactlyInAnyOrder(AuditAction.POST_DELETED, AuditAction.POST_RESTORED);
    } else {
      assertThat(audit.actionsOn(id)).isEmpty();
      assertThat(version(id)).isZero();
    }
  }

  @Test
  void answersNotFoundForAnUnknownPost() throws Exception {
    Account editor = account(Role.EDITOR);

    remove(editor, UUID.randomUUID()).andExpect(status().isNotFound());
    restore(editor, UUID.randomUUID()).andExpect(status().isNotFound());
  }
}
