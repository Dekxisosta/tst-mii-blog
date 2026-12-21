package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PublicPostReadTest extends PublicPostSupport {

  private Map<String, Object> row(Saved post) {
    return jdbc.queryForMap(
        "select view_count, version, updated_at from posts where id = ?", post.id());
  }

  @Test
  void showsTheHtmlAndNothingPrivate() throws Exception {
    Saved post = published(account(Role.AUTHOR), "read " + unique());

    String body =
        mvc.perform(get("/api/v1/posts/{slug}", post.slug()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.contentHtml").value("<p>Some <em>text</em>.</p>\n"))
            .andExpect(jsonPath("$.tags.length()").value(1))
            .andExpect(jsonPath("$.viewCount").value(1))
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(JsonPath.<Map<String, Object>>read(body, "$"))
        .containsOnlyKeys(
            "title",
            "slug",
            "excerpt",
            "author",
            "category",
            "tags",
            "publishedAt",
            "readingTimeMinutes",
            "viewCount",
            "contentHtml");
  }

  @Test
  void countsEveryViewAndChangesNothingElse() throws Exception {
    Saved post = published(account(Role.AUTHOR));
    Map<String, Object> before = row(post);
    Callable<Integer> read =
        () ->
            mvc.perform(get("/api/v1/posts/{slug}", post.slug()))
                .andReturn()
                .getResponse()
                .getStatus();

    List<Integer> statuses = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
      for (Future<Integer> result : pool.invokeAll(Collections.nCopies(8, read))) {
        statuses.add(result.get());
      }
    }

    assertThat(statuses).containsOnly(200);
    assertThat(row(post))
        .containsEntry("view_count", 8L)
        .containsEntry("version", before.get("version"))
        .containsEntry("updated_at", before.get("updated_at"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"DRAFT", "SCHEDULED", "ARCHIVED", "DELETED"})
  void isNotFoundForEveryoneWhileNotPublic(String how) throws Exception {
    Account author = account(Role.AUTHOR);
    Saved post = published(author);
    hide(post, how);

    mvc.perform(get("/api/v1/posts/{slug}", post.slug()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
    send(get("/api/v1/posts/{slug}", post.slug()), author, "").andExpect(status().isNotFound());
    send(get("/api/v1/posts/{slug}", post.slug()), account(Role.ADMIN), "")
        .andExpect(status().isNotFound());
    assertThat(row(post)).containsEntry("view_count", 0L);
  }

  @Test
  void isNotFoundForWhatIsNoSlug() throws Exception {
    for (String slug :
        new String[] {"Not A Slug", "no-such-post", "a".repeat(101), "a" + "-a".repeat(100_000)}) {
      mvc.perform(get("/api/v1/posts/{slug}", slug)).andExpect(status().isNotFound());
    }
  }
}
