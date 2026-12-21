package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * What a client can write through the post endpoints: the Markdown only, and the stored HTML must
 * be safe whatever the Markdown says.
 */
class PostStoredHtmlTest extends PostApiSupport {

  /**
   * Active markup or attributes in the stored HTML. Escaped text such as {@code &lt;img} is fine.
   */
  private static final Pattern ACTIVE =
      Pattern.compile(
          "<\\s*/?\\s*(script|iframe|svg|object|embed|math|style|meta|base|form)\\b"
              + "|<[a-z][^>]*\\son[a-z]+\\s*="
              + "|(href|src|action|formaction|data)\\s*=\\s*[\"']?\\s*(javascript|vbscript|data):",
          Pattern.CASE_INSENSITIVE);

  static Stream<String> hostileMarkdown() {
    return Stream.of(
        "<script>alert(1)</script>",
        "<img src=x onerror=alert(1)>",
        "<svg onload=alert(1)>",
        "<iframe src=\"https://evil.example\"></iframe>",
        "[click](javascript:alert(1))",
        "[click](<javascript:alert(1)>)",
        "[click](JaVaScRiPt:alert(1))",
        "![pic](javascript:alert(1))",
        "<a href=\"javascript:alert(1)\">x</a>",
        "<a href=\"data:text/html,<script>alert(1)</script>\">x</a>",
        "&lt;script&gt;alert(1)&lt;/script&gt; <scr<script>ipt>alert(1)</script>",
        "Text\n\n<div onmouseover=\"alert(1)\">hover</div>\n\n*ok*");
  }

  private static void assertSafe(String html) {
    assertThat(ACTIVE.matcher(html).find()).as("active markup in %s", html).isFalse();
  }

  @ParameterizedTest
  @MethodSource("hostileMarkdown")
  void aCreatedPostStoresNoActiveHtml(String markdown) throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    body.put("contentMd", markdown);

    String created = create(author, body);
    assertSafe(JsonPath.read(created, "$.contentHtml"));

    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));
    assertSafe(storedHtml(id));
  }

  @ParameterizedTest
  @MethodSource("hostileMarkdown")
  void anUpdatedPostStoresNoActiveHtml(String markdown) throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    String created = create(author, body);
    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));
    String slug = JsonPath.read(created, "$.slug");

    body.put("contentMd", markdown);
    body.put("slug", slug);
    body.put("version", 0);
    send(put("/api/v1/posts/{id}", id), author, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.version").value(1));

    assertSafe(storedHtml(id));
  }

  @Test
  void anUpdateTakesOnlyTheWrittenFieldsAndNotTheClientsIdentityOrState() throws Exception {
    Account author = account(Role.AUTHOR);
    Account intruder = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    String created = create(author, body);
    UUID id = UUID.fromString(JsonPath.read(created, "$.id"));
    Timestamp createdAt = createdAt(id);

    body.put("title", "Edited " + unique());
    body.put("version", 0);
    body.put("id", UUID.randomUUID());
    body.put("authorId", intruder.id());
    body.put("authorUsername", intruder.username());
    body.put("status", "PUBLISHED");
    body.put("publishAt", "2020-01-01T00:00:00Z");
    body.put("publishedAt", "2020-01-01T00:00:00Z");
    body.put("deletedAt", "2020-01-01T00:00:00Z");
    body.put("createdAt", "2020-01-01T00:00:00Z");
    body.put("contentHtml", "<script>alert(1)</script>");
    body.put("readingTimeMinutes", 500);
    body.put("viewCount", 99);

    send(put("/api/v1/posts/{id}", id), author, body)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id.toString()))
        .andExpect(jsonPath("$.authorUsername").value(author.username()))
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.publishedAt").isEmpty())
        .andExpect(jsonPath("$.deletedAt").isEmpty())
        .andExpect(jsonPath("$.contentHtml").value("<p>Some <em>text</em>.</p>\n"))
        .andExpect(jsonPath("$.readingTimeMinutes").value(1))
        .andExpect(jsonPath("$.viewCount").value(0))
        .andExpect(jsonPath("$.version").value(1));

    assertThat(jdbc.queryForObject("select author_id from posts where id = ?", UUID.class, id))
        .isEqualTo(author.id());
    assertThat(createdAt(id)).isEqualTo(createdAt);
  }

  private String storedHtml(UUID id) {
    return jdbc.queryForObject("select content_html from posts where id = ?", String.class, id);
  }

  private Timestamp createdAt(UUID id) {
    return jdbc.queryForObject("select created_at from posts where id = ?", Timestamp.class, id);
  }
}
