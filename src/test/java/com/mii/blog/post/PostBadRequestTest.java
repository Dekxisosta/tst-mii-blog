package com.mii.blog.post;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.mii.blog.user.Role;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;

/** Bodies and query strings that are not what the API expects answer 4xx, never 500. */
class PostBadRequestTest extends PostApiSupport {

  /** Each body is a template with one {@code %s} for the category id, where one is needed. */
  static Stream<String> oddBodies() {
    String valid = "\"title\":\"x\",\"contentMd\":\"y\",\"categoryId\":\"%s\"";
    return Stream.of(
        "",
        "   ",
        "null",
        "[]",
        "\"text\"",
        "42",
        "true",
        "{",
        "{\"title\":",
        "{\"title\":\"x\"",
        "[".repeat(5000) + "]".repeat(5000),
        "{\"a\":".repeat(5000) + "1" + "}".repeat(5000),
        "{\"title\":\"x\",\"contentMd\":\"y\",\"categoryId\":\"not-a-uuid\"}",
        "{\"title\":\"x\",\"contentMd\":\"y\",\"categoryId\":{}}",
        "{\"title\":{},\"contentMd\":\"y\",\"categoryId\":\"%s\"}",
        "{\"title\":\"x\",\"contentMd\":[\"y\"],\"categoryId\":\"%s\"}",
        "{" + valid + ",\"tags\":\"notalist\"}",
        "{" + valid + ",\"tags\":[{\"a\":1}]}",
        "{" + valid + ",\"tags\":[[\"a\"]]}",
        "{" + valid + ",\"tags\":[null]}",
        "{" + valid + ",\"slug\":{}}",
        "{" + valid + ",\"version\":\"abc\"}",
        "{" + valid + ",\"version\":{}}",
        "{" + valid + ",\"version\":99999999999999999999}",
        "{" + valid + ",\"version\":-1}");
  }

  @ParameterizedTest
  @MethodSource("oddBodies")
  void refusesOddBodiesWithA4xxAnswer(String template) throws Exception {
    Account author = account(Role.AUTHOR);
    String body = template.contains("%s") ? template.formatted(uncategorized()) : template;

    int code = send(post("/api/v1/posts"), author, body).andReturn().getResponse().getStatus();
    assertThat(code).isBetween(400, 499);

    // The same bodies must not break a change either.
    UUID id = UUID.fromString(JsonPath.read(create(author, draft()), "$.id"));
    int changed =
        send(put("/api/v1/posts/{id}", id), author, body).andReturn().getResponse().getStatus();
    assertThat(changed).isBetween(400, 499);
  }

  @Test
  void refusesAnotherMediaTypeAndNonJsonBytes() throws Exception {
    Account author = account(Role.AUTHOR);
    mvc.perform(
            post("/api/v1/posts")
                .header("Authorization", "Bearer " + author.token())
                .contentType(MediaType.TEXT_PLAIN)
                .content(json.writeValueAsString(draft())))
        .andExpect(status().isUnsupportedMediaType());
    mvc.perform(
            post("/api/v1/posts")
                .header("Authorization", "Bearer " + author.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(new byte[] {(byte) 0xFF, (byte) 0xFE, 0x00, 0x7B}))
        .andExpect(status().isBadRequest());
  }

  @Test
  void refusesAPostIdThatIsNotAUuid() throws Exception {
    Account author = account(Role.AUTHOR);
    send(put("/api/v1/posts/{id}", "not-a-uuid"), author, draft())
        .andExpect(status().isBadRequest());
    send(get("/api/v1/me/posts/{id}", "not-a-uuid"), author, "").andExpect(status().isBadRequest());
  }

  @ParameterizedTest
  @CsvSource({
    "page,abc",
    "page,1000000",
    "page,1.5",
    "page,-0",
    "page,+1",
    "size,abc",
    "size,1000",
    "size,-5",
    "size,0.5",
    "status,",
    "status,published",
    "status,DRAFTS",
    "deleted,TRUE",
    "deleted,1",
    "deleted,"
  })
  void refusesBadPagingAndFilters(String name, String value) throws Exception {
    send(get("/api/v1/me/posts?{name}={value}", name, value), account(Role.AUTHOR), "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors[0].field").value(name));
  }

  @Test
  void refusesARepeatedFilter() throws Exception {
    send(get("/api/v1/me/posts?status=DRAFT&status=DRAFT"), account(Role.AUTHOR), "")
        .andExpect(status().isBadRequest());
  }

  @Test
  void aPageBeyondTheLastIsEmptyAndTheLargestAllowedSizeWorks() throws Exception {
    Account author = account(Role.AUTHOR);
    create(author, draft());

    send(get("/api/v1/me/posts?page=999999&size=100"), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(0))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.size").value(100));
    send(get("/api/v1/me/posts?size=1"), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(1));
  }

  @Test
  void unknownQueryParametersAreIgnored() throws Exception {
    Account author = account(Role.AUTHOR);
    create(author, draft());
    send(get("/api/v1/me/posts?sort=title,asc&filter=x"), author, "")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1));
  }
}
