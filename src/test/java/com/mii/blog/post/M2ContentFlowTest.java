package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

/**
 * One post through its whole life, as the API users see it: a category, a draft, edits by its
 * author and an editor, the revisions, a schedule that the scheduler publishes, the public reads,
 * the slug rules, archive, delete and restore.
 */
class M2ContentFlowTest extends PostLifecycleSupport {

  @Autowired private PostScheduler scheduler;

  @Test
  void aPostGoesFromDraftToPublicToArchiveAndBackThroughRestore() throws Exception {
    Account editor = account(Role.EDITOR);
    Account author = account(Role.AUTHOR);
    String suffix = unique();

    // An editor makes the category; its slug comes from the name.
    String categoryBody =
        send(
                post("/api/v1/categories"),
                editor,
                Map.of("name", "Flow " + suffix, "description", "For the flow"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.slug").value("flow-" + suffix))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String categoryId = JsonPath.read(categoryBody, "$.id");
    String categorySlug = "flow-" + suffix;

    // The author writes a draft. Tags are trimmed and counted by slug: "Java" and " java " are one.
    Map<String, Object> form = new HashMap<>();
    form.put("title", "Flow Post " + suffix);
    form.put("contentMd", "Some *text* here.");
    form.put("excerpt", "Short");
    form.put("categoryId", categoryId);
    form.put("tags", List.of("Java", " java ", "Spring"));
    String created = create(author, form);
    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));
    String oldSlug = "flow-post-" + suffix;
    assertThat(JsonPath.<String>read(created, "$.slug")).isEqualTo(oldSlug);
    assertThat(JsonPath.<String>read(created, "$.status")).isEqualTo("DRAFT");
    assertThat(JsonPath.<Integer>read(created, "$.tags.length()")).isEqualTo(2);
    assertThat(JsonPath.<Object>read(created, "$.publishedAt")).isNull();

    // The author changes the title: the slug stays, the version moves on.
    form.put("title", "Flow Story " + suffix);
    save(author, id, form, 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
    assertThat(slugOf(id)).isEqualTo(oldSlug);

    // An editor changes another author's text: the change is audited with the editor as actor.
    form.put("contentMd", "Edited by an editor *here*.");
    save(editor, id, form, 1).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from audit_log where target_id = ? and action = 'POST_UPDATED'"
                    + " and actor_id = ?",
                Integer.class,
                id,
                editor.id()))
        .isEqualTo(1);

    // Three revisions, newest first, each with the editor who saved it.
    send(get("/api/v1/posts/{id}/revisions", id), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3))
        .andExpect(jsonPath("$[0].contentMd").value("Edited by an editor *here*."))
        .andExpect(jsonPath("$[0].editorUsername").value(editor.username()))
        .andExpect(jsonPath("$[2].editorUsername").value(author.username()));

    // A save with a version read before the editor's change is refused, and changes nothing.
    save(author, id, form, 0).andExpect(status().isConflict());
    assertThat(version(id)).isEqualTo(2);

    // Before the first publication the slug may change; the old one is kept for redirects.
    String newSlug = "flow-story-" + suffix;
    form.put("slug", newSlug);
    save(author, id, form, 2)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.slug").value(newSlug));
    assertThat(
            jdbc.queryForObject(
                "select count(*) from post_slug_history where post_id = ? and old_slug = ?",
                Integer.class,
                id,
                oldSlug))
        .isEqualTo(1);

    // A schedule in the past is refused; a future one is accepted and hides the post.
    change(author, id, "SCHEDULED", clock.instant().minusSeconds(60))
        .andExpect(status().isConflict());
    assertThat(statusOf(id)).isEqualTo("DRAFT");
    change(author, id, "SCHEDULED", clock.instant().plus(Duration.ofHours(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("SCHEDULED"));
    mvc.perform(get("/api/v1/posts/{slug}", newSlug)).andExpect(status().isNotFound());

    // Time passes; the scheduler's own run publishes the post.
    clock.advance(Duration.ofHours(2));
    scheduler.publishDue();
    String published =
        send(get("/api/v1/me/posts/{id}", id), author, "")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PUBLISHED"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String publishedAt = JsonPath.read(published, "$.publishedAt");
    assertThat(publishedAt).isNotNull();

    // Visitors read it: HTML, reading time, and one view per read that changes nothing else.
    long versionBeforeRead = version(id);
    mvc.perform(get("/api/v1/posts/{slug}", newSlug))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contentHtml").value(containsString("<em>here</em>")))
        .andExpect(jsonPath("$.readingTimeMinutes").value(1))
        .andExpect(jsonPath("$.viewCount").value(1));
    mvc.perform(get("/api/v1/posts/{slug}", newSlug)).andExpect(jsonPath("$.viewCount").value(2));
    assertThat(version(id)).isEqualTo(versionBeforeRead);

    // It is in the public list, under its category and its tag.
    mvc.perform(get("/api/v1/posts").param("category", categorySlug))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content[*].slug", hasItem(newSlug)));
    mvc.perform(get("/api/v1/posts").param("tag", "java"))
        .andExpect(jsonPath("$.content[*].slug", hasItem(newSlug)));

    // Once published the slug is locked; the old one now leads to the current one.
    Map<String, Object> renamed = withTitle(form, "Flow Story " + suffix);
    renamed.put("slug", "flow-other-" + suffix);
    save(author, id, renamed, version(id))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type", containsString("slug-locked")));
    assertThat(slugOf(id)).isEqualTo(newSlug);
    mvc.perform(get("/api/v1/posts/{slug}", oldSlug))
        .andExpect(status().isMovedPermanently())
        .andExpect(redirectedUrl("/api/v1/posts/" + newSlug));

    // Archived: no longer public, not even under the old slug, which now answers 404.
    change(author, id, "ARCHIVED", null).andExpect(status().isOk());
    mvc.perform(get("/api/v1/posts/{slug}", newSlug)).andExpect(status().isNotFound());
    mvc.perform(get("/api/v1/posts/{slug}", oldSlug)).andExpect(status().isNotFound());
    send(get("/api/v1/me/posts").param("status", "ARCHIVED"), author, "")
        .andExpect(jsonPath("$.content[*].id", hasItem(id.toString())));

    // Deleted: gone from the public and from the default own list, still in the deleted one.
    send(delete("/api/v1/posts/{id}", id), author, "").andExpect(status().isNoContent());
    mvc.perform(get("/api/v1/posts/{slug}", newSlug)).andExpect(status().isNotFound());
    send(get("/api/v1/me/posts"), author, "")
        .andExpect(jsonPath("$.content[*].id", not(hasItem(id.toString()))));
    send(get("/api/v1/me/posts").param("deleted", "true"), author, "")
        .andExpect(jsonPath("$.content[*].id", hasItem(id.toString())));
    // The author still reads the revisions of a deleted post.
    send(get("/api/v1/posts/{id}/revisions", id), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(3));

    // Restored: back as it was before the delete, same status, same first publication.
    send(post("/api/v1/posts/{id}/restore", id), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.deletedAt").value(nullValue()))
        .andExpect(jsonPath("$.status").value("ARCHIVED"))
        .andExpect(jsonPath("$.publishedAt").value(publishedAt));
    mvc.perform(get("/api/v1/posts/{slug}", newSlug)).andExpect(status().isNotFound());
  }

  /**
   * Twenty-five edits in a row leave twenty revisions; a burst of four saves that name the same
   * version lets one through, and the list still ends with twenty.
   */
  @Test
  void revisionsStayAtTwentyAfterSequentialAndConcurrentSaves() throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> form = new HashMap<>(draft());
    UUID id = UUID.fromString(JsonPath.read(create(author, form), "$.id"));

    for (int i = 1; i <= 25; i++) {
      save(author, id, withTitle(form, "Title " + i), version(id)).andExpect(status().isOk());
    }
    assertThat(revisionTitles(author, id)).hasSize(20).first().isEqualTo("Title 25");

    // All four name the version read here, so only one of them can be the next version.
    long current = version(id);
    Callable<Integer> burst =
        () -> {
          Map<String, Object> copy = withTitle(form, "Burst " + UUID.randomUUID());
          return save(author, id, copy, current).andReturn().getResponse().getStatus();
        };
    List<Integer> statuses = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
      List<Callable<Integer>> four = List.of(burst, burst, burst, burst);
      for (Future<Integer> result : pool.invokeAll(four)) {
        statuses.add(result.get());
      }
    }

    assertThat(statuses).containsExactlyInAnyOrder(200, 409, 409, 409);
    List<String> titles = revisionTitles(author, id);
    assertThat(titles).hasSize(20);
    assertThat(titles.get(0))
        .isEqualTo(jdbc.queryForObject("select title from posts where id = ?", String.class, id));
  }

  private ResultActions save(Account who, UUID id, Map<String, Object> form, long version)
      throws Exception {
    Map<String, Object> body = new HashMap<>(form);
    body.put("version", version);
    return send(put("/api/v1/posts/{id}", id), who, body);
  }

  private static Map<String, Object> withTitle(Map<String, Object> form, String title) {
    Map<String, Object> copy = new HashMap<>(form);
    copy.put("title", title);
    return copy;
  }

  private List<String> revisionTitles(Account author, UUID id) throws Exception {
    String body =
        send(get("/api/v1/posts/{id}/revisions", id), author, "")
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$[*].title");
  }

  private String slugOf(UUID id) {
    return jdbc.queryForObject("select slug from posts where id = ?", String.class, id);
  }

  private String statusOf(UUID id) {
    return jdbc.queryForObject("select status from posts where id = ?", String.class, id);
  }
}
