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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;

/** Who may read and change a post that someone else wrote, and who may not write at all. */
class PostOwnershipTest extends PostApiSupport {

  private UUID saved(Account author) throws Exception {
    return UUID.fromString(JsonPath.read(create(author, draft()), "$.id"));
  }

  /** Only a published, undeleted post of another author is visible to them, so only it says 403. */
  @ParameterizedTest
  @CsvSource({
    "DRAFT,false,404",
    "SCHEDULED,false,404",
    "ARCHIVED,false,404",
    "PUBLISHED,true,404",
    "PUBLISHED,false,403"
  })
  void anotherAuthorsPostIsNotFoundUnlessPublicThenForbidden(
      String state, boolean deleted, int expected) throws Exception {
    UUID id = saved(account(Role.AUTHOR));
    jdbc.update(
        "update posts set status = ?, deleted_at = case when ? then now() end where id = ?",
        state,
        deleted,
        id);
    Account other = account(Role.AUTHOR);
    Map<String, Object> change = draft();
    change.put("title", "Hijack " + unique());
    change.put("version", 0);

    send(put("/api/v1/posts/{id}", id), other, change).andExpect(status().is(expected));
    send(get("/api/v1/me/posts/{id}", id), other, "").andExpect(status().is(expected));

    if (expected == 404) {
      send(get("/api/v1/me/posts/{id}", id), other, "")
          .andExpect(jsonPath("$.type").value("urn:mii:problem:post-not-found"));
    }
    assertThat(jdbc.queryForObject("select title from posts where id = ?", String.class, id))
        .doesNotStartWith("Hijack");
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void theOwnListNeedsAnAuthorOrAbove(Role role) throws Exception {
    send(get("/api/v1/me/posts"), account(role), "")
        .andExpect(role == Role.USER ? status().isForbidden() : status().isOk());
  }

  @Test
  void aDemotedAuthorLosesReadAndWriteAccessToTheirPosts() throws Exception {
    Account author = account(Role.AUTHOR);
    UUID id = saved(author);
    jdbc.update("update users set role = 'USER' where id = ?", author.id());

    send(get("/api/v1/me/posts"), author, "").andExpect(status().isForbidden());
    send(get("/api/v1/me/posts/{id}", id), author, "").andExpect(status().isForbidden());
    send(post("/api/v1/posts"), author, draft()).andExpect(status().isForbidden());
  }

  @Test
  void writingNeedsASignIn() throws Exception {
    UUID id = saved(account(Role.AUTHOR));
    jdbc.update("update posts set status = 'PUBLISHED' where id = ?", id);

    mvc.perform(
            post("/api/v1/posts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(draft())))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:unauthorized"));
    mvc.perform(
            put("/api/v1/posts/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("version", 0))))
        .andExpect(status().isUnauthorized());
  }
}
