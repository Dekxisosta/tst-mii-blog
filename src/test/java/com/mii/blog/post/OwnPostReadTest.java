package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

class OwnPostReadTest extends PostApiSupport {

  @Autowired private EntityManagerFactory factory;

  private UUID saved(Account author, String title) throws Exception {
    Map<String, Object> body = draft();
    body.put("title", title);
    body.put("tags", List.of("b " + title, "A " + title));
    return UUID.fromString(JsonPath.read(create(author, body), "$.id"));
  }

  @Test
  void listsOwnPostsByLatestChangeWithoutContent() throws Exception {
    Account author = account(Role.AUTHOR);
    String first = unique();
    String second = unique();
    UUID older = saved(author, first);
    saved(author, second);
    saved(account(Role.AUTHOR), unique());

    send(get("/api/v1/me/posts"), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.content[0].title").value(second))
        .andExpect(jsonPath("$.content[0].tags[0]").value("A " + second))
        .andExpect(jsonPath("$.content[0].tags[1]").value("b " + second))
        .andExpect(jsonPath("$.content[0].authorUsername").value(author.username()))
        .andExpect(jsonPath("$.content[0].contentMd").doesNotExist())
        .andExpect(jsonPath("$.content[0].contentHtml").doesNotExist());

    Map<String, Object> change = draft();
    change.put("version", 0);
    send(put("/api/v1/posts/{id}", older), author, change).andExpect(status().isOk());
    send(get("/api/v1/me/posts?size=1"), author, "")
        .andExpect(jsonPath("$.content[0].id").value(older.toString()))
        .andExpect(jsonPath("$.totalPages").value(2));
  }

  @Test
  void filtersByStatusAndKeepsDeletedPostsApart() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID draft = saved(author, unique());
    UUID archived = saved(author, unique());
    UUID deleted = saved(author, unique());
    jdbc.update("update posts set status = 'ARCHIVED' where id = ?", archived);
    jdbc.update("update posts set deleted_at = now() where id = ?", deleted);

    send(get("/api/v1/me/posts?status=DRAFT"), author, "")
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(draft.toString()));
    send(get("/api/v1/me/posts"), author, "").andExpect(jsonPath("$.totalElements").value(2));
    send(get("/api/v1/me/posts?deleted=true"), author, "")
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.content[0].id").value(deleted.toString()))
        .andExpect(jsonPath("$.content[0].deletedAt").isNotEmpty());
  }

  @ParameterizedTest
  @ValueSource(strings = {"status=draft", "deleted=yes", "page=-1", "size=0", "size=101"})
  void refusesABadQuery(String query) throws Exception {
    send(get("/api/v1/me/posts?" + query), account(Role.AUTHOR), "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value(query.split("=")[0]));
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheAuthorAndEditorsReadADraft(Role role) throws Exception {
    UUID id = saved(account(Role.AUTHOR), unique());
    Account other = account(role);
    boolean editor = role == Role.EDITOR || role == Role.ADMIN;

    send(get("/api/v1/me/posts/{id}", id), other, "")
        .andExpect(
            editor
                ? status().isOk()
                : role == Role.AUTHOR ? status().isNotFound() : status().isForbidden());
    jdbc.update("update posts set status = 'PUBLISHED' where id = ?", id);
    send(get("/api/v1/me/posts/{id}", id), other, "")
        .andExpect(editor ? status().isOk() : status().isForbidden());
  }

  @Test
  void needsASignIn() throws Exception {
    mvc.perform(get("/api/v1/me/posts")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/me/posts/{id}", UUID.randomUUID()))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void listsAnyNumberOfPostsWithTheSameQueries() throws Exception {
    Account author = account(Role.AUTHOR);
    saved(author, unique());
    long forOne = statementsForTheList(author);
    saved(author, unique());
    saved(author, unique());

    assertThat(statementsForTheList(author)).isEqualTo(forOne);
  }

  private long statementsForTheList(Account author) throws Exception {
    Statistics statistics = factory.unwrap(SessionFactory.class).getStatistics();
    statistics.setStatisticsEnabled(true);
    statistics.clear();
    try {
      send(get("/api/v1/me/posts"), author, "").andExpect(status().isOk());
      return statistics.getPrepareStatementCount();
    } finally {
      statistics.setStatisticsEnabled(false);
    }
  }
}
