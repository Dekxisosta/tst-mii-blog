package com.mii.blog.post;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** A category that posts use cannot be deleted; the rule is the API's, so it is tested here. */
class PostCategoryInUseTest extends PostApiSupport {

  private String newCategory(Account editor) throws Exception {
    String body =
        send(post("/api/v1/categories"), editor, Map.of("name", "Cat " + unique()))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JsonPath.read(body, "$.id");
  }

  @Test
  void aCategoryWithPostsCannotBeDeletedEvenWhenThePostsAreDeleted() throws Exception {
    Account editor = account(Role.EDITOR);
    String category = newCategory(editor);
    Map<String, Object> body = draft();
    body.put("categoryId", category);
    UUID post = UUID.fromString(JsonPath.read(create(account(Role.AUTHOR), body), "$.id"));

    send(delete("/api/v1/categories/{id}", category), editor, "")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:category-in-use"));

    jdbc.update("update posts set deleted_at = now() where id = ?", post);
    send(delete("/api/v1/categories/{id}", category), editor, "")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:category-in-use"));
  }

  @Test
  void aCategoryIsDeletableOnceNoPostUsesIt() throws Exception {
    Account editor = account(Role.EDITOR);
    Account author = account(Role.AUTHOR);
    String category = newCategory(editor);
    Map<String, Object> body = draft();
    body.put("categoryId", category);
    UUID post = UUID.fromString(JsonPath.read(create(author, body), "$.id"));

    body.put("categoryId", uncategorized().toString());
    body.put("version", 0);
    send(put("/api/v1/posts/{id}", post), author, body).andExpect(status().isOk());

    send(delete("/api/v1/categories/{id}", category), editor, "").andExpect(status().isNoContent());
    send(get("/api/v1/categories"), editor, "")
        .andExpect(jsonPath("$[?(@.id == '%s')]".formatted(category)).isEmpty());
  }
}
