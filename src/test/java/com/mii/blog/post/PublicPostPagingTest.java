package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PublicPostPagingTest extends PublicPostSupport {

  /** Five published posts, newest first in the list. */
  private List<Saved> fivePosts(Account author) throws Exception {
    List<Saved> posts = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      posts.add(published(author));
    }
    for (int i = 0; i < posts.size(); i++) {
      jdbc.update(
          "update posts set published_at = now() - (? * interval '1 minute') where id = ?",
          i,
          posts.get(i).id());
    }
    return posts;
  }

  @Test
  void pagesGoThroughEveryPostOnceNewestFirst() throws Exception {
    Account author = account(Role.AUTHOR);
    List<Saved> posts = fivePosts(author);

    List<List<String>> pages = new ArrayList<>();
    for (int page = 0; page < 3; page++) {
      String body =
          mvc.perform(
                  get("/api/v1/posts?author={name}&size=2&page={page}", author.username(), page))
              .andExpect(status().isOk())
              .andExpect(jsonPath("$.page").value(page))
              .andExpect(jsonPath("$.size").value(2))
              .andExpect(jsonPath("$.totalElements").value(5))
              .andExpect(jsonPath("$.totalPages").value(3))
              .andReturn()
              .getResponse()
              .getContentAsString();
      pages.add(JsonPath.read(body, "$.content[*].slug"));
    }

    assertThat(pages)
        .containsExactly(
            List.of(posts.get(0).slug(), posts.get(1).slug()),
            List.of(posts.get(2).slug(), posts.get(3).slug()),
            List.of(posts.get(4).slug()));
  }

  @Test
  void aPageBeyondTheLastIsEmptyAndKeepsTheTotal() throws Exception {
    Account author = account(Role.AUTHOR);
    fivePosts(author);

    mvc.perform(get("/api/v1/posts?author={name}&size=2&page=3", author.username()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isEmpty())
        .andExpect(jsonPath("$.totalElements").value(5))
        .andExpect(jsonPath("$.totalPages").value(3));
  }

  @Test
  void defaultsToTwentyPerPage() throws Exception {
    Account author = account(Role.AUTHOR);
    fivePosts(author);

    mvc.perform(get("/api/v1/posts?author={name}", author.username()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(20))
        .andExpect(jsonPath("$.content.length()").value(5))
        .andExpect(jsonPath("$.totalPages").value(1));
  }

  @Test
  void equalPublicationTimesStillGiveEachPostOnce() throws Exception {
    Account author = account(Role.AUTHOR);
    List<Saved> posts = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      posts.add(published(author));
    }
    jdbc.update(
        "update posts set published_at = now() - interval '1 day' where author_id = ?",
        author.id());

    List<String> seen = new ArrayList<>();
    for (int page = 0; page < 3; page++) {
      String body =
          mvc.perform(
                  get("/api/v1/posts?author={name}&size=2&page={page}", author.username(), page))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      List<String> slugs = JsonPath.read(body, "$.content[*].slug");
      seen.addAll(slugs);
    }

    assertThat(seen)
        .hasSize(5)
        .containsExactlyInAnyOrderElementsOf(posts.stream().map(Saved::slug).toList());
  }
}
