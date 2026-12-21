package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.web.servlet.ResultActions;

class PostRevisionListTest extends PostRevisionSupport {

  private ResultActions revisions(Account account, UUID id) throws Exception {
    return send(get("/api/v1/posts/{id}/revisions", id), account, "");
  }

  @Test
  void listsTheLatestFirstWithTheEditorsNames() throws Exception {
    Account author = account(Role.AUTHOR);
    Account editor = account(Role.EDITOR);
    Draft draft = saved(author);
    change(editor, draft, "title", "Second");
    change(author, draft, "title", "Third");
    // The order must not depend on the times, which can be equal.
    jdbc.update(
        "update post_revisions set created_at = '2026-01-01T00:00:00Z' where post_id = ?",
        draft.id());

    String body =
        revisions(author, draft.id())
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))
            .andExpect(jsonPath("$[0].title").value("Third"))
            .andExpect(jsonPath("$[1].title").value("Second"))
            .andExpect(jsonPath("$[1].editorUsername").value(editor.username()))
            .andExpect(jsonPath("$[2].editorUsername").value(author.username()))
            .andExpect(jsonPath("$[2].contentMd").value("Some *text*."))
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat(JsonPath.<Map<String, Object>>read(body, "$[0]"))
        .containsOnlyKeys("id", "editorUsername", "title", "contentMd", "createdAt");
  }

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyTheAuthorAndEditorsReadThem(Role role) throws Exception {
    Draft draft = saved(account(Role.AUTHOR));
    Account other = account(role);
    boolean editor = role == Role.EDITOR || role == Role.ADMIN;

    revisions(other, draft.id())
        .andExpect(
            editor
                ? status().isOk()
                : role == Role.AUTHOR ? status().isNotFound() : status().isForbidden());
    jdbc.update("update posts set status = 'PUBLISHED' where id = ?", draft.id());
    revisions(other, draft.id()).andExpect(editor ? status().isOk() : status().isForbidden());
  }

  @Test
  void staysReadableForTheAuthorOfADeletedPost() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    jdbc.update("update posts set deleted_at = now() where id = ?", draft.id());

    revisions(author, draft.id()).andExpect(status().isOk());
    revisions(account(Role.AUTHOR), draft.id()).andExpect(status().isNotFound());
  }

  @Test
  void refusesADemotedAuthorAStrangerAndAnUnknownPost() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);

    mvc.perform(get("/api/v1/posts/{id}/revisions", draft.id()))
        .andExpect(status().isUnauthorized());
    revisions(author, UUID.randomUUID()).andExpect(status().isNotFound());
    jdbc.update("update users set role = 'USER' where id = ?", author.id());
    revisions(author, draft.id()).andExpect(status().isForbidden());
  }
}
