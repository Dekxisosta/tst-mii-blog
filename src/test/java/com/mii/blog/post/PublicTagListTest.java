package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PublicTagListTest extends PublicPostSupport {

  @Test
  void countsOnlyPublicPostsAndListsOnlyTheirTags() throws Exception {
    Account author = account(Role.AUTHOR);
    String shared = "shared-" + unique();
    String hidden = "hidden-" + unique();
    published(author, shared);
    published(author, shared);
    for (String how : new String[] {"DRAFT", "SCHEDULED", "ARCHIVED", "DELETED"}) {
      hide(published(author, shared, hidden), how);
    }

    String body =
        mvc.perform(get("/api/v1/tags"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    List<Map<String, Object>> found = JsonPath.read(body, "$[?(@.slug == '" + shared + "')]");
    assertThat(found).containsExactly(Map.of("name", shared, "slug", shared, "postCount", 2));
    assertThat(body).doesNotContain(hidden);
  }
}
