package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PostRevisionRecordingTest extends PostRevisionSupport {

  @Test
  void recordsTheTextAtCreationAndWhenItChanges() throws Exception {
    Account author = account(Role.AUTHOR);
    Account editor = account(Role.EDITOR);
    Draft draft = saved(author);
    String first = (String) draft.body().get("title");

    change(author, draft, "contentMd", "New text");
    change(editor, draft, "title", "New title");

    assertThat(storedTitles(draft)).containsExactly(first, first, "New title");
    assertThat(
            jdbc.queryForList(
                "select editor_id::text || ' ' || content_md from post_revisions"
                    + " where post_id = ? order by sequence_number",
                String.class,
                draft.id()))
        .containsExactly(
            author.id() + " Some *text*.", author.id() + " New text", editor.id() + " New text");
  }

  @Test
  void recordsNothingForOtherChanges() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);

    change(author, draft, "excerpt", "Short");
    change(author, draft, "tags", List.of("rev " + unique()));
    change(author, draft, "slug", "rev-" + unique());
    send(
            patch("/api/v1/posts/{id}/status", draft.id()),
            author,
            Map.of("status", "PUBLISHED", "version", draft.body().get("version")))
        .andExpect(status().isOk());

    assertThat(storedTitles(draft)).hasSize(1);
  }

  @Test
  void aRefusedChangeRecordsNothing() throws Exception {
    Account author = account(Role.AUTHOR);
    Draft draft = saved(author);
    draft.body().put("title", "Never saved");
    draft.body().put("version", 5);

    update(author, draft).andExpect(status().isConflict());

    assertThat(storedTitles(draft)).hasSize(1);
  }
}
