package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.test.web.servlet.ResultActions;

/** A saved draft, and changes to it. */
abstract class PostRevisionSupport extends PostApiSupport {

  /** The request holds what was saved last, with the version to send next. */
  protected record Draft(UUID id, Map<String, Object> body) {}

  protected Draft saved(Account author) throws Exception {
    Map<String, Object> body = draft();
    String created = create(author, body);
    body.put("version", 0);
    return new Draft(UUID.fromString(JsonPath.read(created, "$.id")), body);
  }

  protected ResultActions update(Account account, Draft draft) throws Exception {
    return send(put("/api/v1/posts/{id}", draft.id()), account, draft.body());
  }

  /** Changes one field, saves, and moves the draft on to the new version. */
  protected void change(Account account, Draft draft, String field, Object value) throws Exception {
    draft.body().put(field, value);
    String response = update(account, draft).andReturn().getResponse().getContentAsString();
    draft.body().put("version", JsonPath.<Integer>read(response, "$.version"));
  }

  /** The stored titles, oldest first. */
  protected List<String> storedTitles(Draft draft) {
    return jdbc.queryForList(
        "select title from post_revisions where post_id = ? order by sequence_number",
        String.class,
        draft.id());
  }
}
