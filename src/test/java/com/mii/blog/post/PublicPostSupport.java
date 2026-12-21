package com.mii.blog.post;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;

/** Posts in any state, made directly so that reads can be tested on their own. */
abstract class PublicPostSupport extends PostApiSupport {

  protected record Saved(UUID id, String slug) {}

  /** A published post with these tags. */
  protected Saved published(Account author, String... tags) throws Exception {
    var body = draft();
    body.put("tags", List.of(tags));
    body.put("excerpt", "Short");
    String created = create(author, body);
    Saved post =
        new Saved(
            UUID.fromString(JsonPath.read(created, "$.id")), JsonPath.read(created, "$.slug"));
    jdbc.update(
        "update posts set status = 'PUBLISHED', published_at = now() where id = ?", post.id());
    return post;
  }

  /** Makes the post one that the public must not see. */
  protected void hide(Saved post, String how) {
    if (how.equals("DELETED")) {
      jdbc.update("update posts set deleted_at = now() where id = ?", post.id());
    } else {
      jdbc.update("update posts set status = ? where id = ?", how, post.id());
    }
  }
}
