package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class PostCreateTest extends PostApiSupport {

  @ParameterizedTest
  @EnumSource(Role.class)
  void onlyAuthorsAndAboveCreate(Role role) throws Exception {
    send(post("/api/v1/posts"), account(role), draft())
        .andExpect(role == Role.USER ? status().isForbidden() : status().isCreated());
  }

  @Test
  void createsADraftAndTakesNothingElseFromTheClient() throws Exception {
    Account author = account(Role.AUTHOR);
    String word = unique();
    Map<String, Object> body = draft();
    body.put("title", "  Hello " + word + " ");
    body.put("excerpt", " ");
    body.put("tags", List.of("Zeta " + word, "alpha " + word, "ZETA " + word));
    body.put("authorId", account(Role.AUTHOR).id());
    body.put("status", "PUBLISHED");
    body.put("contentHtml", "<script>alert(1)</script>");
    body.put("viewCount", 99);
    body.put("publishedAt", "2020-01-01T00:00:00Z");

    send(post("/api/v1/posts"), author, body)
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.authorUsername").value(author.username()))
        .andExpect(jsonPath("$.title").value("Hello " + word))
        .andExpect(jsonPath("$.slug").value("hello-" + word))
        .andExpect(jsonPath("$.excerpt").isEmpty())
        .andExpect(jsonPath("$.contentHtml").value("<p>Some <em>text</em>.</p>\n"))
        .andExpect(jsonPath("$.tags[0]").value("alpha " + word))
        .andExpect(jsonPath("$.tags[1]").value("Zeta " + word))
        .andExpect(jsonPath("$.tags.length()").value(2))
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.publishedAt").isEmpty())
        .andExpect(jsonPath("$.viewCount").value(0))
        .andExpect(jsonPath("$.version").value(0))
        .andExpect(jsonPath("$.readingTimeMinutes").value(1))
        .andExpect(jsonPath("$.createdAt").isNotEmpty());
  }

  static Stream<Arguments> badFields() {
    return Stream.of(
        Arguments.of("title", null),
        Arguments.of("title", "  "),
        Arguments.of("title", "x".repeat(201)),
        Arguments.of("title", "a\u0000b"),
        Arguments.of("contentMd", null),
        Arguments.of("contentMd", "x".repeat(100_001)),
        Arguments.of("contentMd", "a\u0000b"),
        Arguments.of("contentMd", "*a **a ".repeat(100) + "b" + " a** a*".repeat(100)),
        Arguments.of("excerpt", "x".repeat(501)),
        Arguments.of("excerpt", "a\u0000b"),
        Arguments.of("categoryId", null),
        Arguments.of("categoryId", UUID.randomUUID()),
        Arguments.of("tags", Collections.nCopies(101, "same")),
        Arguments.of("tags", List.of("a\u0000b")),
        Arguments.of("tags", List.of("x".repeat(51))),
        Arguments.of("slug", "Not A Slug"),
        Arguments.of("slug", "a".repeat(101)));
  }

  @ParameterizedTest
  @MethodSource("badFields")
  void refusesBadInput(String field, Object value) throws Exception {
    Map<String, Object> body = draft();
    body.put(field, value);

    send(post("/api/v1/posts"), account(Role.AUTHOR), body)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:validation"))
        .andExpect(jsonPath("$.errors[0].field").value(field));
  }

  @Test
  void survivesHalfACharacter() throws Exception {
    String body =
        "{\"title\":\"a\\ud800\",\"contentMd\":\"b\\udc00\",\"excerpt\":\"\\ud800\","
            + "\"tags\":[\"c\\ud800\"],\"categoryId\":\"%s\"}".formatted(uncategorized());

    send(post("/api/v1/posts"), account(Role.AUTHOR), body)
        .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(201, 400));
  }

  @Test
  void numbersASlugThatIsTakenAndRefusesAChosenOne() throws Exception {
    Account author = account(Role.AUTHOR);
    Map<String, Object> body = draft();
    String word = unique();

    // Long titles are cut, so the number must still fit.
    body.put("title", word + " " + "b".repeat(150));
    String first = JsonPath.read(create(author, body), "$.slug");
    String second = JsonPath.read(create(author, body), "$.slug");
    String third = JsonPath.read(create(author, body), "$.slug");

    assertThat(first).hasSize(100);
    assertThat(second).hasSize(100).endsWith("-2");
    assertThat(third).hasSize(100).endsWith("-3");

    body.put("slug", first);
    send(post("/api/v1/posts"), author, body)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.type").value("urn:mii:problem:slug-taken"));
  }

  @Test
  void countsAnOldSlugAsTaken() throws Exception {
    Account author = account(Role.AUTHOR);
    String word = unique();
    Map<String, Object> body = draft();
    body.put("title", word);
    String created = create(author, body);
    jdbc.update(
        "insert into post_slug_history (id, post_id, old_slug, created_at)"
            + " values (gen_random_uuid(), ?::uuid, ?, now())",
        JsonPath.<String>read(created, "$.id"),
        word + "-2");

    assertThat(JsonPath.<String>read(create(author, body), "$.slug")).isEqualTo(word + "-3");
    body.put("slug", word + "-2");
    send(post("/api/v1/posts"), author, body).andExpect(status().isConflict());
  }

  @Test
  void givesPostsSavedAtOnceTheirOwnSlugs() throws Exception {
    Account author = account(Role.AUTHOR);
    String word = unique();
    Map<String, Object> body = draft();
    body.put("title", word);
    body.put("tags", List.of("new " + word));
    Callable<String> save = () -> JsonPath.read(create(author, body), "$.slug");

    List<String> slugs = new ArrayList<>();
    try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
      for (Future<String> result : pool.invokeAll(Collections.nCopies(4, save))) {
        slugs.add(result.get());
      }
    }

    assertThat(slugs).containsExactlyInAnyOrder(word, word + "-2", word + "-3", word + "-4");
  }
}
