package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mii.blog.user.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PublicPostRedirectTest extends PublicPostSupport {

  /** A published post that had another slug before; returns that one. */
  private String renamed(Saved post) {
    String old = "old-" + unique();
    jdbc.update(
        "insert into post_slug_history (id, post_id, old_slug, created_at)"
            + " values (gen_random_uuid(), ?, ?, now())",
        post.id(),
        old);
    return old;
  }

  @Test
  void redirectsAnOldSlugToTheCurrentOne() throws Exception {
    Saved post = published(account(Role.AUTHOR));

    mvc.perform(get("/api/v1/posts/{slug}", renamed(post)))
        .andExpect(status().isMovedPermanently())
        .andExpect(header().string("Location", "/api/v1/posts/" + post.slug()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"DRAFT", "SCHEDULED", "ARCHIVED", "DELETED"})
  void givesAwayNothingWhileThePostIsNotPublic(String how) throws Exception {
    Account author = account(Role.AUTHOR);
    Saved post = published(author);
    String old = renamed(post);
    hide(post, how);

    send(get("/api/v1/posts/{slug}", old), author, "")
        .andExpect(status().isNotFound())
        .andExpect(header().doesNotExist("Location"));
  }
}
