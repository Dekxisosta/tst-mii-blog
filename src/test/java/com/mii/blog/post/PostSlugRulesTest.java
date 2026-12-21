package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PostSlugRulesTest extends PostApiSupport {

  @Test
  void aDeletedPostKeepsItsSlugTakenForCreateAndChange() throws Exception {
    Account author = account(Role.AUTHOR);
    String slug = "gone-" + unique();
    Map<String, Object> body = draft();
    body.put("slug", slug);
    UUID deleted = UUID.fromString(JsonPath.read(create(author, body), "$.id"));
    jdbc.update("update posts set deleted_at = now() where id = ?", deleted);

    send(post("/api/v1/posts"), author, body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:slug-taken"));

    Map<String, Object> other = draft();
    UUID id = UUID.fromString(JsonPath.read(create(author, other), "$.id"));
    other.put("slug", slug);
    other.put("version", 0);
    send(put("/api/v1/posts/{id}", id), author, other)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:slug-taken"));
  }

  @Test
  void aTitleWithNoLettersGetsTheFallbackSlugAndNumbersItAsUsual() throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    body.put("title", "日本語 ✨ !!!");

    String first = JsonPath.read(create(author, body), "$.slug");
    String second = JsonPath.read(create(author, body), "$.slug");

    assertThat(first).matches("post(-\\d+)?");
    assertThat(second).matches("post(-\\d+)?").isNotEqualTo(first);
  }

  @Test
  void anExplicitSlugThatIsNotValidIsRefusedAndNothingIsSaved() throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    body.put("slug", "-leading");
    send(post("/api/v1/posts"), author, body).andExpect(status().isBadRequest());
    body.put("slug", "double--hyphen");
    send(post("/api/v1/posts"), author, body).andExpect(status().isBadRequest());

    assertThat(
            jdbc.queryForObject(
                "select count(*) from posts where author_id = ?", Long.class, author.id()))
        .isZero();
  }
}
