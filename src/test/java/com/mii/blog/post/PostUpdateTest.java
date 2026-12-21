package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.admin.AuditAction;
import com.mii.blog.admin.AuditLog;
import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

class PostUpdateTest extends PostApiSupport {

  @Autowired private AuditLog audit;

  private record Draft(UUID id, String slug, Map<String, Object> body) {}

  /** A saved draft, with the request that would save it again unchanged. */
  private Draft saved(Account author) throws Exception {
    Map<String, Object> body = draft();
    String created = create(author, body);
    body.put("version", 0);
    return new Draft(
        UUID.fromString(JsonPath.read(created, "$.id")), JsonPath.read(created, "$.slug"), body);
  }

  private ResultActions update(Account account, Draft draft) throws Exception {
    return send(put("/api/v1/posts/{id}", draft.id()), account, draft.body());
  }

  private void publish(UUID id) {
    jdbc.update("update posts set status = 'PUBLISHED', published_at = now() where id = ?", id);
  }

  @Test
  void changesThePostAndKeepsItsSlug() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    draft.body().put("title", "Another " + unique());
    draft.body().put("contentMd", "**new** " + "word ".repeat(300));
    draft.body().put("excerpt", "Short");

    update(author, draft)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.slug").value(draft.slug()))
        .andExpect(jsonPath("$.excerpt").value("Short"))
        .andExpect(jsonPath("$.readingTimeMinutes").value(2))
        .andExpect(jsonPath("$.version").value(1));
    assertThat(audit.actionsOn(draft.id())).isEmpty();
  }

  @Test
  void aChangeOfTagsAloneIsAChangeAndNoChangeIsNone() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);

    update(author, draft).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));

    draft.body().put("tags", List.of("only " + unique()));
    String changed = update(author, draft).andReturn().getResponse().getContentAsString();

    assertThat(JsonPath.<Integer>read(changed, "$.version")).isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select updated_at > created_at from posts where id = ?",
                Boolean.class,
                draft.id()))
        .isTrue();
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheAuthorAndEditorsChangeAPost(Role role) throws Exception {
    Draft draft = saved(account(Role.AUTHOR));
    draft.body().put("title", "Taken over " + unique());
    Account other = account(role);
    boolean editor = role == Role.EDITOR || role == Role.ADMIN;

    update(other, draft)
        .andExpect(
            editor
                ? status().isOk()
                : role == Role.AUTHOR ? status().isNotFound() : status().isForbidden());

    publish(draft.id());
    draft.body().put("title", "Again " + unique());
    draft.body().put("version", editor ? 1 : 0);
    update(other, draft).andExpect(editor ? status().isOk() : status().isForbidden());

    assertThat(audit.actionsOn(draft.id()))
        .isEqualTo(
            editor ? List.of(AuditAction.POST_UPDATED, AuditAction.POST_UPDATED) : List.of());
  }

  @Test
  void aDemotedAuthorCannotTouchTheirPost() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    jdbc.update("update users set role = 'USER' where id = ?", author.id());

    update(author, draft).andExpect(status().isForbidden());
  }

  @Test
  void aDeletedOrUnknownPostIsNotFound() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    jdbc.update("update posts set deleted_at = now() where id = ?", draft.id());

    update(author, draft)
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
    send(put("/api/v1/posts/{id}", UUID.randomUUID()), author, draft.body())
        .andExpect(status().isNotFound());
  }

  @Test
  void refusesAStaleOrMissingVersion() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    draft.body().put("version", 7);

    update(author, draft)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:stale-version"));

    draft.body().remove("version");
    update(author, draft)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value("version"));
  }

  @Test
  void ofChangesMadeAtOnceOnlyOneWins() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    draft.body().put("title", "Race " + unique());
    Callable<Integer> change = () -> update(author, draft).andReturn().getResponse().getStatus();

    List<Integer> statuses = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
      for (Future<Integer> result : pool.invokeAll(Collections.nCopies(4, change))) {
        statuses.add(result.get());
      }
    }

    assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
  }

  @Test
  void keepsTheOldSlugsAndGivesThemToNoOneElse() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    Draft other = saved(author);
    String next = "next-" + unique();

    draft.body().put("slug", next);
    update(author, draft).andExpect(status().isOk()).andExpect(jsonPath("$.slug").value(next));
    other.body().put("slug", draft.slug());
    update(author, other)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:slug-taken"));

    // Back to the first one, and forth again.
    draft.body().put("slug", draft.slug());
    draft.body().put("version", 1);
    update(author, draft).andExpect(status().isOk());
    draft.body().put("slug", next);
    draft.body().put("version", 2);
    update(author, draft).andExpect(status().isOk());

    assertThat(
            jdbc.queryForList(
                "select old_slug from post_slug_history where post_id = ?",
                String.class,
                draft.id()))
        .containsExactly(draft.slug());
  }

  @Test
  void locksTheSlugOnceThePostWasPublished() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    publish(draft.id());
    jdbc.update("update posts set status = 'DRAFT' where id = ?", draft.id());
    draft.body().put("slug", "late-" + unique());

    update(author, draft)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:slug-locked"));

    draft.body().put("slug", draft.slug());
    update(author, draft).andExpect(status().isOk());
  }
}
