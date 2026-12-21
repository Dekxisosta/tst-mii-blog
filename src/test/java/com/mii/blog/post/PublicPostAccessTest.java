package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The public endpoints for signed-in staff, and what reading them leaves behind. */
class PublicPostAccessTest extends PublicPostSupport {

  @ParameterizedTest
  @ValueSource(strings = {"DRAFT", "SCHEDULED", "ARCHIVED", "DELETED"})
  void editorsAndAdminsSeeNothingNonPublicOnAnyPublicEndpoint(String how) throws Exception {
    Account author = account(Role.AUTHOR);
    String tag = "hidden-" + unique();
    Saved post = published(author, tag);
    hide(post, how);

    for (Account viewer : List.of(account(Role.EDITOR), account(Role.ADMIN))) {
      send(get("/api/v1/posts/{slug}", post.slug()), viewer, "").andExpect(status().isNotFound());
      send(get("/api/v1/posts?author={name}", author.username()), viewer, "")
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.totalElements").value(0));
      String tags =
          send(get("/api/v1/tags"), viewer, "")
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(tags).doesNotContain(tag);
    }
  }

  @Test
  void tagsShowOnlyTheirNameSlugAndCount() throws Exception {
    String tag = "shape-" + unique();
    published(account(Role.AUTHOR), tag);

    String body =
        mvc.perform(get("/api/v1/tags"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    List<Map<String, Object>> found = JsonPath.read(body, "$[?(@.slug == '" + tag + "')]");
    assertThat(found).hasSize(1);
    assertThat(found.get(0)).containsOnlyKeys("name", "slug", "postCount");
  }

  @Test
  void aListOrAnOldSlugCountsNoView() throws Exception {
    Account author = account(Role.AUTHOR);
    Saved post = published(author);
    jdbc.update(
        "insert into post_slug_history (id, post_id, old_slug, created_at)"
            + " values (gen_random_uuid(), ?, ?, now())",
        post.id(),
        "old-" + unique());
    String old =
        jdbc.queryForObject(
            "select old_slug from post_slug_history where post_id = ?", String.class, post.id());
    Map<String, Object> before = rowOf(post);

    mvc.perform(get("/api/v1/posts?author={name}", author.username()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1));
    mvc.perform(get("/api/v1/posts/{slug}", old)).andExpect(status().isMovedPermanently());
    mvc.perform(get("/api/v1/tags")).andExpect(status().isOk());

    assertThat(rowOf(post)).isEqualTo(before).containsEntry("view_count", 0L);
  }

  private Map<String, Object> rowOf(Saved post) {
    return jdbc.queryForMap(
        "select view_count, version, updated_at from posts where id = ?", post.id());
  }
}
