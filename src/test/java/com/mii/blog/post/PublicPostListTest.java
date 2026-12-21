package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PublicPostListTest extends PublicPostSupport {

  @Test
  void showsAnyoneThePublicFieldsAndNoMore() throws Exception {
    Account author = account(Role.AUTHOR);
    String word = unique();
    Saved older = published(author, "b " + word, "A " + word);
    Saved newer = published(author);
    jdbc.update("update users set enabled = false where id = ?", author.id());

    String page =
        mvc.perform(get("/api/v1/posts?author=" + author.username().toUpperCase()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[0].slug").value(newer.slug()))
            .andExpect(jsonPath("$.content[1].slug").value(older.slug()))
            .andExpect(jsonPath("$.content[1].tags[0].slug").value("a-" + word))
            .andExpect(jsonPath("$.content[1].category.slug").value("uncategorized"))
            .andReturn()
            .getResponse()
            .getContentAsString();

    Map<String, Object> first = JsonPath.read(page, "$.content[0]");
    assertThat(first)
        .containsOnlyKeys(
            "title",
            "slug",
            "excerpt",
            "author",
            "category",
            "tags",
            "publishedAt",
            "readingTimeMinutes",
            "viewCount");
    assertThat(JsonPath.<Map<String, Object>>read(page, "$.content[0].author"))
        .containsOnlyKeys("username", "displayName");
    assertThat(page).doesNotContain("@example.com", older.id().toString());
  }

  @ParameterizedTest
  @ValueSource(strings = {"DRAFT", "SCHEDULED", "ARCHIVED", "DELETED"})
  void leavesOutWhatIsNotPublicEvenForItsAuthor(String how) throws Exception {
    Account author = account(Role.AUTHOR);
    hide(published(author), how);

    send(get("/api/v1/posts?author=" + author.username()), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(0));
  }

  @Test
  void combinesTheFilters() throws Exception {
    Account author = account(Role.AUTHOR);
    String word = unique();
    Saved tagged = published(author, word);
    published(author);
    published(account(Role.AUTHOR), word);

    mvc.perform(get("/api/v1/posts?tag=" + word)).andExpect(jsonPath("$.totalElements").value(2));
    mvc.perform(
            get(
                "/api/v1/posts?category=uncategorized&tag=%s&author=%s&size=1"
                    .formatted(word, author.username())))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].slug").value(tagged.slug()));
    mvc.perform(get("/api/v1/posts?category=no-such-" + word))
        .andExpect(jsonPath("$.totalElements").value(0));
    mvc.perform(get("/api/v1/posts?page=999999&size=100"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isEmpty());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "page=-1",
        "page=99999999999999999999",
        "size=0",
        "size=101",
        "category=A%20B",
        "category=a%00",
        "tag=%00",
        "tag=a&tag=b",
        "author=%00abc",
        "author=a'--"
      })
  void refusesABadQuery(String query) throws Exception {
    mvc.perform(get("/api/v1/posts?" + query.replace("%20", " ").replace("%00", "\u0000")))
        .andExpect(status().isBadRequest());
  }

  @Test
  void refusesAFilterTooLongToMatch() throws Exception {
    mvc.perform(get("/api/v1/posts").param("tag", "a" + "-a".repeat(100_000)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void opensNothingButReading() throws Exception {
    mvc.perform(post("/api/v1/posts")).andExpect(status().isUnauthorized());
    mvc.perform(put("/api/v1/posts/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/posts/{id}/revisions", UUID.randomUUID()))
        .andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/me/posts")).andExpect(status().isUnauthorized());
  }
}
